STEP TRACKER - how to get your APK (pick one)

A) GitHub (no Android Studio needed)
   1. Create a free account at github.com and make a new repository.
   2. Upload the CONTENTS of this folder (including the hidden .github folder).
   3. Open the repo's "Actions" tab > "Build APK" > it runs automatically (about 3-5 min).
   4. Open the finished run > Artifacts > download "step-tracker-apk" > unzip > app-debug.apk.

B) Android Studio
   File > Open this folder > wait for Gradle sync > Build > Build Bundle(s)/APK(s) > Build APK(s).
   The file appears in app/build/outputs/apk/debug/app-debug.apk

C) Command line (needs JDK 17 + Android SDK + Gradle 8.9)
   gradle assembleDebug

INSTALL ON PHONE
   Copy app-debug.apk to the phone, open it, allow "Install unknown apps" when asked.
   On first launch, allow Physical activity and Notifications.
   Add the widget: long-press home screen > Widgets > Step Tracker.
