package io.github.michalkonwiak.snipmood.help

import android.content.Intent
import android.net.Uri
import io.github.michalkonwiak.snipmood.core.PhoneNumber

/** Ways to reach the close person. Each opens another app with the number filled in, and the user sends or calls there. */
enum class Handoff {
	CALL,
	ASK_TO_CALL_BACK,
}

/** The dialer with the number typed in. It needs no permission and does not call by itself. */
internal fun dialIntent(phone: PhoneNumber): Intent = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", phone.value, null))

/** A text message with fixed words, written in the messaging app and sent only from there. */
internal fun callBackIntent(phone: PhoneNumber, text: String): Intent =
	Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", phone.value, null)).putExtra("sms_body", text)
