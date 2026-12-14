@file:Suppress("DEPRECATION")

package dev.lingooverlay

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.*

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("style", MODE_PRIVATE) }
    private val mint = Color.rgb(121, 232, 192)
    private val muted = Color.rgb(177, 192, 209)
    private val panel = Color.rgb(29, 38, 51)
    private val ink = Color.rgb(16, 21, 29)
    private lateinit var status: TextView
    private lateinit var action: Button
    private lateinit var preview: TextView
    private lateinit var terms: Button
    private val settings = mutableListOf<View>()
    private var askedNotifications = false

    private fun shape(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun label(value: String, size: Int, tint: Int = Color.WHITE) = TextView(this).apply {
        text = value
        textSize = size.toFloat()
        setTextColor(tint)
        if (size >= 18) typeface = Typeface.DEFAULT_BOLD
    }

    private fun button(title: String) = Button(this).apply {
        text = title
        isAllCaps = false
        textSize = 15f
        background = shape(panel, 14)
        setTextColor(Color.WHITE)
    }

    private fun LinearLayout.line(view: View, gap: Int = 0, heightDp: Int = 0) {
        addView(view, LinearLayout.LayoutParams(-1, if (heightDp == 0) -2 else dp(heightDp)).apply {
            topMargin = dp(gap)
        })
    }

    private fun LinearLayout.options(names: List<String>, current: Int, choose: (Int) -> Unit) {
        val row = LinearLayout(this@MainActivity).apply {
            background = shape(panel, 16)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        val choices = names.map { button(it) }
        fun select(index: Int) {
            choices.forEachIndexed { i, view ->
                view.background = shape(if (index == i) mint else panel, 12)
                view.setTextColor(if (index == i) ink else muted)
                view.isSelected = index == i
            }
        }
        choices.forEachIndexed { i, view ->
            settings.add(view)
            row.addView(view, LinearLayout.LayoutParams(0, dp(48), 1f))
            view.setOnClickListener { select(i); choose(i); preview.applyCaptionStyle() }
        }
        select(current)
        line(row, 10)
    }

    private fun LinearLayout.slider(title: String, key: String, range: IntRange, default: Int, unit: String) {
        val value = prefs.getInt(key, default)
        val header = label("$title    $value$unit", 15)
        line(header, 18)
        val bar = SeekBar(this@MainActivity).apply {
            min = range.first
            max = range.last
            progress = value
            contentDescription = title
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                    header.text = "$title    $value$unit"
                    prefs.edit().putInt(key, value).apply()
                    preview.applyCaptionStyle()
                }
                override fun onStartTrackingTouch(bar: SeekBar) {}
                override fun onStopTrackingTouch(bar: SeekBar) {}
            })
        }
        settings.add(bar)
        line(bar, 0, 48)
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        askedNotifications = state?.getBoolean("asked") ?: false
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            setOnApplyWindowInsetsListener { view, insets ->
                view.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                    insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
                insets
            }
        }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(20), dp(22), dp(32))
        }
        scroll.addView(body)
        with(body) {
            line(label("ON DEVICE   /   WHISPER BASE", 12, mint).apply { letterSpacing = 0.12f })
            line(label("LingoOverlay", 32), 6)
            status = label("", 15, muted)
            line(status, 5)
            action = button("").apply {
                textSize = 17f
                typeface = Typeface.DEFAULT_BOLD
                setOnClickListener {
                    if (Session.running) stopService(Intent(this@MainActivity, CaptionService::class.java))
                    else advance()
                }
            }
            line(action, 18, 56)
            line(label("Android asks for audio and sharing access. Only playback audio is processed. Drag captions to move them.", 14, muted), 12)
            val card = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    intArrayOf(Color.rgb(39, 86, 89), Color.rgb(44, 46, 79))).apply {
                    cornerRadius = dp(20).toFloat()
                }
                setPadding(dp(16), dp(14), dp(16), dp(18))
                line(label("PREVIEW", 11, mint).apply { letterSpacing = 0.12f })
                preview = label("Sabi ko, wait lang muna.", 20).apply { applyCaptionStyle() }
                line(preview, 22)
            }
            line(card, 20)
            line(label("Speech hint", 18), 22)
            val languages = listOf("tl", "auto", "en")
            options(listOf("Tagalog", "Auto", "English"), languages.indexOf(prefs.getString("language", "tl"))) {
                prefs.edit().putString("language", languages[it]).apply()
            }
            line(label("Try Tagalog for Taglish. Auto detects the language of each short clip.", 14, muted), 8)
            terms = button("Names & expressions").apply { setOnClickListener { editTerms() } }
            settings.add(terms)
            line(terms, 14, 50)
            slider("Text size", "size", 14..32, 20, " sp")
            slider("Background", "opacity", 0..100, 80, "%")
            options(listOf("White", "Yellow"), if (prefs.getBoolean("yellow", false)) 1 else 0) {
                prefs.edit().putBoolean("yellow", it == 1).apply()
            }
            line(label("Some players block audio capture. Stop captions to edit your settings.", 14, muted), 16)
        }
        setContentView(scroll)
    }

    private fun editTerms() {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            filters = arrayOf(InputFilter.LengthFilter(1500))
            minLines = 3
            maxLines = 6
            hint = "Fiona, Kuya Berto, Jho = Joe"
            setText(prefs.getString("terms", ""))
            gravity = Gravity.TOP
        }
        AlertDialog.Builder(this).setTitle("Names & expressions")
            .setMessage("Separate up to 40 terms with commas or new lines. Use Name = heard words for an exact alias. Close matches use 50% sound and 50% spelling.")
            .setView(input).setNegativeButton("Cancel", null)
            .setPositiveButton("Save") { _, _ ->
                prefs.edit().putString("terms", input.text.toString()).apply()
            }.show()
    }

    override fun onStart() {
        super.onStart()
        Session.observer = ::render
        render()
    }

    override fun onStop() {
        Session.observer = null
        super.onStop()
    }

    private fun render() {
        status.text = Session.status
        action.text = if (Session.running) "Stop captions" else "Start captions"
        action.background = shape(if (Session.running) Color.rgb(255, 168, 150) else mint, 16)
        action.setTextColor(ink)
        settings.forEach { it.isEnabled = !Session.running }
    }

    override fun onSaveInstanceState(out: Bundle) {
        out.putBoolean("asked", askedNotifications)
        super.onSaveInstanceState(out)
    }

    private fun granted(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private fun advance() {
        if (Session.running) return
        val step = nextStep(Settings.canDrawOverlays(this), granted(Manifest.permission.RECORD_AUDIO),
            Build.VERSION.SDK_INT >= 33 && !askedNotifications && !granted(Manifest.permission.POST_NOTIFICATIONS))
        try {
            when (step) {
                Step.OVERLAY -> {
                    Toast.makeText(this, "Allow LingoOverlay to display over other apps, then return.", Toast.LENGTH_LONG).show()
                    startActivityForResult(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")), step.ordinal)
                }
                Step.AUDIO -> requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), step.ordinal)
                Step.NOTIFICATIONS -> {
                    askedNotifications = true
                    requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), step.ordinal)
                }
                Step.SHARE -> startActivityForResult(
                    getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent(), step.ordinal)
            }
        } catch (_: RuntimeException) {
            Session.update(false, "Could not open permission settings on this device.")
        }
    }

    override fun onRequestPermissionsResult(code: Int, names: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, names, results)
        if (canContinue(Step.entries[code], results.firstOrNull() == PackageManager.PERMISSION_GRANTED)) advance()
        else Session.update(false, "Allow audio access in App info to capture playback.")
    }

    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        super.onActivityResult(code, result, data)
        if (Session.running) return
        when (code) {
            Step.OVERLAY.ordinal -> if (canContinue(Step.OVERLAY, Settings.canDrawOverlays(this))) advance()
                else Session.update(false, "Allow display over other apps to show captions.")
            Step.SHARE.ordinal -> if (canContinue(Step.SHARE, result == RESULT_OK && data != null)) {
                try {
                    startForegroundService(Intent(this, CaptionService::class.java).putExtra("grant", data))
                    Session.update(true, "Starting captions…")
                } catch (_: RuntimeException) {
                    Session.update(false, "Could not start playback capture.")
                }
            } else Session.update(false, "Sharing cancelled")
        }
    }
}
