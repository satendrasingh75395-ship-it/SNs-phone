SNS Phone refreshed source files

Copy each file to the exact matching path in your GitHub repository:
- app/src/main/java/com/sns/phone/MainActivity.kt
- app/src/main/java/com/sns/phone/SNSInCallService.kt
- app/src/main/java/com/sns/phone/SNSInCallActivity.kt
- app/src/main/AndroidManifest.xml

Keep app/build.gradle.kts unchanged.

Important limitations:
- This code has not been run through your repository's GitHub Actions in this chat. Run Actions after replacing files.
- Call-log deletion can still be denied by Android/OEM policy.
- Manual recording captures microphone input only; it cannot guarantee both sides of a cellular call.
- Auto-recording toggle stores a preference only; automatic cellular-call capture is not implemented.
- Saving a contact opens the Android Contacts save screen; choose Phone/Google/SIM there if offered.
- Default Phone role must be accepted in Android's system prompt.
