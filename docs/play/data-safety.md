# Google Play forms

Answers for Play Console, checked against the release manifest (`:app:verifyReleaseManifest`) and the dependency list (`license-report`). Check them again before each release that changes either.

## Data safety

| Question | Answer | Why |
|---|---|---|
| Does your app collect or share any of the required user data types? | No | No network permission, no SDK that sends data. ONNX Runtime telemetry is off and cannot reach a network ([dependency network review](../research-and-sources.md#dependency-network-review)). |
| Is all of the user data collected by your app encrypted in transit? | Not asked when nothing is collected | |
| Do you provide a way for users to request that their data is deleted? | Not asked when nothing is collected | Uninstalling deletes everything the app stored. |

Sharing an export through the Android share sheet is started by the user and goes to an app they choose, so it is not collection or sharing by Snipmood.

## Other declarations

| Form | Answer |
|---|---|
| Privacy policy URL | The public address of [privacy-policy.md](privacy-policy.md). The repository must be public, or the file published elsewhere, before submission. |
| Ads | No ads. |
| App access | No login. All features are available without restrictions. |
| Target audience | 18 and over. The app is not designed for children, so the Families policy does not apply. |
| Content rating | No violence, sexuality, language, gambling, or drugs. No user-to-user communication inside the app. No location sharing. No purchases. |
| News app | No. |
| Health, financial, or government features | None. |
| Trader status (Digital Services Act) | Not a trader. The app is free, with no ads, payments, or data sale. |
| Permissions | None declared. |
