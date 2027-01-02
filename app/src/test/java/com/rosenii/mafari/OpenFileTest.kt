/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari

import com.rosenii.mafari.util.isApk
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenFileTest {
    @Test fun apkDetection() {
        assertTrue(isApk("App.APK", "application/octet-stream"))
        assertTrue(isApk("download", "application/vnd.android.package-archive"))
        assertFalse(isApk("a.zip", "application/zip"))
    }
}
