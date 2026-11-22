import javax.xml.parsers.DocumentBuilderFactory
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.w3c.dom.Element
import java.io.File

private const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
private val COMPONENT_TAGS = listOf("activity", "activity-alias", "service", "receiver", "provider")
private val DATA_EXTRACTION_DOMAINS = listOf(
	"root", "file", "database", "sharedpref", "external",
	"device_root", "device_file", "device_database", "device_sharedpref",
)
private val FULL_BACKUP_DOMAINS = listOf("root", "file", "database", "sharedpref", "external")

abstract class CheckManifestTask : DefaultTask() {
	@get:InputFile
	@get:PathSensitive(PathSensitivity.NONE)
	abstract val mergedManifest: RegularFileProperty

	@get:InputFile
	@get:PathSensitive(PathSensitivity.RELATIVE)
	abstract val permissionAllowlist: RegularFileProperty

	@get:InputFile
	@get:PathSensitive(PathSensitivity.RELATIVE)
	abstract val exportedAllowlist: RegularFileProperty

	@get:InputFile
	@get:PathSensitive(PathSensitivity.RELATIVE)
	abstract val forbiddenComponents: RegularFileProperty

	@get:InputFile
	@get:PathSensitive(PathSensitivity.RELATIVE)
	abstract val dataExtractionRules: RegularFileProperty

	@get:InputFile
	@get:PathSensitive(PathSensitivity.RELATIVE)
	abstract val fullBackupRules: RegularFileProperty

	@get:Input
	abstract val applicationId: Property<String>

	@get:Input
	abstract val requireNotDebuggable: Property<Boolean>

	@TaskAction
	fun check() {
		val problems = mutableListOf<String>()
		val manifest = parse(mergedManifest.get().asFile)
		val application = manifest.children("application").single()

		val allowedPermissions = readList(permissionAllowlist.get().asFile)
			.map { it.replace("{applicationId}", applicationId.get()) }
			.toSet()
		listOf("uses-permission", "uses-permission-sdk-23").flatMap { manifest.children(it) }
			.map { it.androidAttr("name") }
			.filterNot { it in allowedPermissions }
			.forEach { problems += "permission not in allowlist: $it" }

		if (requireNotDebuggable.get() && application.androidAttr("debuggable") == "true") {
			problems += "release manifest is debuggable"
		}
		if (application.androidAttr("allowBackup") != "false") {
			problems += "android:allowBackup must be \"false\""
		}
		if (application.androidAttr("dataExtractionRules").isEmpty()) {
			problems += "android:dataExtractionRules is missing"
		}
		if (application.androidAttr("fullBackupContent").isEmpty()) {
			problems += "android:fullBackupContent is missing"
		}

		val allowedExported = readList(exportedAllowlist.get().asFile).toSet()
		val exported = COMPONENT_TAGS.flatMap { application.children(it) }
			.filter { it.androidAttr("exported") == "true" }
			.map { it.androidAttr("name") }
			.toSet()
		(exported - allowedExported).forEach { problems += "exported component not in allowlist: $it" }
		(allowedExported - exported).forEach { problems += "allowlisted component is no longer exported, remove it: $it" }

		val forbiddenPrefixes = readList(forbiddenComponents.get().asFile)
		COMPONENT_TAGS.flatMap { application.children(it) }
			.map { it.androidAttr("name") }
			.filter { name -> forbiddenPrefixes.any { name.startsWith(it) } }
			.forEach { problems += "forbidden component (telemetry or network) in manifest: $it" }

		val extraction = parse(dataExtractionRules.get().asFile)
		for (section in listOf("cloud-backup", "device-transfer")) {
			val element = extraction.children(section).singleOrNull()
			if (element == null) {
				problems += "data extraction rules have no <$section> section"
				continue
			}
			missingExcludes(element, DATA_EXTRACTION_DOMAINS).forEach { problems += "<$section> does not exclude domain $it" }
		}
		missingExcludes(parse(fullBackupRules.get().asFile), FULL_BACKUP_DOMAINS)
			.forEach { problems += "full backup rules do not exclude domain $it" }

		if (problems.isNotEmpty()) {
			throw GradleException(
				"Manifest check failed for ${mergedManifest.get().asFile.name} (docs/adr/0002-offline-first-architecture.md):\n" +
					problems.joinToString("\n") { "  - $it" },
			)
		}
	}

	private fun missingExcludes(parent: Element, domains: List<String>): List<String> {
		val excluded = parent.children("exclude").filter { it.getAttribute("path") == "." }.map { it.getAttribute("domain") }.toSet()
		return domains.filterNot { it in excluded }
	}

	private fun parse(file: File): Element {
		val factory = DocumentBuilderFactory.newInstance()
		factory.isNamespaceAware = true
		factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
		return factory.newDocumentBuilder().parse(file).documentElement
	}

	private fun readList(file: File): List<String> =
		file.readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }

	private fun Element.children(tag: String): List<Element> {
		val nodes = childNodes
		return (0 until nodes.length).map { nodes.item(it) }.filterIsInstance<Element>().filter { it.tagName == tag }
	}

	private fun Element.androidAttr(name: String): String = getAttributeNS(ANDROID_NS, name)
}
