package com.vignan.tracker

import android.util.Log

actual fun appLogError(tag: String, message: String) { Log.e(tag, message) }
