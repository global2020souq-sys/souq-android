# R8 rules for the release build (AUDIT_REPORT #4).
# The default proguard-android-optimize.txt plus the consumer rules shipped inside the AndroidX,
# OkHttp, media3 and Coil libraries cover most of the app. Add only rules that a build or a
# release smoke test proves necessary, each with a one-line reason.
