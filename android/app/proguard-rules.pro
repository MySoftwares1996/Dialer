# React Native ships its own consumer rules. Keep our native layer (bridge methods are found by annotation,
# services/receivers by the manifest) so shrinking can never break a call.
-keep class com.mysoftwares.dialer.** { *; }
