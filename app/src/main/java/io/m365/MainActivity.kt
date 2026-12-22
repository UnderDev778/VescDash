package io.m365

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowInsets
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.ArrayAdapter
import android.widget.FrameLayout
import org.json.JSONObject

class MainActivity : Activity() {
    private lateinit var web: WebView
    private lateinit var ble: Ble
    private var dialog: AlertDialog? = null
    private lateinit var choices: ArrayAdapter<String>
    private val devices = linkedMapOf<String,Device>()
    private var waiting = false

    private fun emit(kind:String, value:String) {
        if (isDestroyed || isFinishing) return
        if (kind == "ready") window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (kind == "error") {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            dialog?.dismiss()
        }
        web.evaluateJavascript("window.nativeEvent?.(${JSONObject.quote(kind)},${JSONObject.quote(value)})",null)
    }

    private fun picker() {
        devices.clear()
        choices = ArrayAdapter(this,android.R.layout.simple_list_item_1)
        dialog = AlertDialog.Builder(this)
            .setTitle("Scanning for devices…")
            .setAdapter(choices) { _, i -> devices.values.elementAtOrNull(i)?.let { ble.connect(it) } }
            .setNegativeButton("Stop") { _, _ -> cancelScan() }
            .setOnCancelListener { cancelScan() }.show()
        ble.scan()
    }

    private fun cancelScan() {
        ble.stop()
        emit("error",IDLE)
    }

    inner class Bridge {
        @JavascriptInterface fun scan() = runOnUiThread {
            if (permissions.any { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }) {
                waiting = true
                requestPermissions(permissions,4)
            } else picker()
        }
        @JavascriptInterface fun read(id:String) = runOnUiThread { ble.read(id) }
        @JavascriptInterface fun stop() = runOnUiThread {
            waiting = false
            dialog?.dismiss()
            ble.stop()
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Back closes a dialog or returns to the gauges before leaving the app.
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        web.evaluateJavascript("window.nativeBack?.() === true") { handled ->
            if (handled != "true") finish()
        }
    }

    override fun onRequestPermissionsResult(code:Int, names:Array<out String>, results:IntArray) {
        super.onRequestPermissionsResult(code,names,results)
        if (code != 4 || !waiting) return
        waiting = false
        if (permissions.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) picker()
        else emit("error","Bluetooth permission required")
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        web = WebView(this)
        web.setBackgroundColor(0xff303030.toInt())
        // Pad a parent view: WebView does not reliably honour its own padding.
        val root = FrameLayout(this)
        root.setBackgroundColor(0xff303030.toInt())
        root.addView(web)
        root.setOnApplyWindowInsetsListener { view, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                WindowInsets.CONSUMED
            } else {
                view.setPadding(insets.systemWindowInsetLeft,insets.systemWindowInsetTop,insets.systemWindowInsetRight,insets.systemWindowInsetBottom)
                insets
            }
        }
        setContentView(root)
        ble = Ble(this,::emit) { list ->
            list.forEach { devices[it.address] = it }
            choices.setNotifyOnChange(false)
            choices.clear()
            choices.addAll(devices.values.map { "${it.name}\n${it.address}   ${it.signal} dBm" })
            choices.notifyDataSetChanged()
        }
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            blockNetworkLoads = true
        }
        web.webViewClient = object:WebViewClient() {
            override fun shouldOverrideUrlLoading(view:WebView, request:WebResourceRequest) = true
        }
        web.addJavascriptInterface(Bridge(),"AndroidBle")
        val html = runCatching { assets.open("index.html").bufferedReader().use { it.readText() } }
            .getOrDefault("<body style='background:#303030;color:#eee;font:18px sans-serif;padding:24px'>The dashboard files are missing from this APK. Rebuild it with the Build VescDash APK workflow.</body>")
        web.loadDataWithBaseURL("https://vescdash.invalid/",html,"text/html","UTF-8",null)
    }

    override fun onStop() {
        super.onStop()
        if (!waiting) {
            dialog?.dismiss()
            cancelScan()
        }
    }

    override fun onDestroy() {
        ble.stop()
        dialog?.dismiss()
        web.destroy()
        super.onDestroy()
    }
}
