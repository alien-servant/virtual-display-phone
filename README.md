# alienX display

The companion Android APK for **alienX display control center**. It places a full-screen, touch-through transparent pixel layer above the phone screen. Unpainted pixels have alpha 0, so the phone display underneath remains visible.

Control it from the GitHub web app: https://alien-servant.github.io/alien-virtual-display/

## Build
Open the Actions tab, run **Build Android APK**, then download the `virtual-display-debug-apk` artifact from the completed workflow.

Install the APK, allow **Display over other apps**, enter the same private channel code as the Control Center, and start the layer.

## Wake lock and limits
A partial CPU wake lock is held while the overlay service runs so it can continue polling when the screen is off. It is released when the service stops. It does not keep the screen illuminated and does not prevent Android from killing this ordinary background service. This app deliberately creates no notification, so Android may stop it at any time; reopen the APK and start it again if needed.

## Relay security
The prototype uses the public ntfy.sh relay without account authentication. Anyone who learns the channel code can draw on or stop the overlay. Use a long random secret code and never publish it. Do not use this prototype for sensitive content.
