# SPDX-License-Identifier: GPL-3.0-only
# Copyright (C) 2026 Slant Tech
# Add project specific ProGuard rules here.
# By default, the flags in this file are appended to flags specified
# in the Android SDK tools proguard-defaults.txt.
#
# For more details, see
#   https://developer.android.com/studio/build/shrink-code

# Google Tink (used by androidx.security:security-crypto) references
# error-prone annotations for compile-time static analysis only.
# They are not needed at runtime.
-dontwarn com.google.errorprone.annotations.**
