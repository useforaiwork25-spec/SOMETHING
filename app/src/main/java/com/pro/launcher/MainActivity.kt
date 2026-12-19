package com.pro.launcher

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.*
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.BatteryManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.*
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import java.text.SimpleDateFormat
import java.util.*

data class AppInfo(
    val originalLabel: String,
    val packageName: String,
    val icon: Drawable,
    var displayLabel: String = originalLabel
)

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: SharedPreferences
    private lateinit var rootLayout: LinearLayout
    private lateinit var headerLayout: LinearLayout
    private lateinit var clockText: TextView
    private lateinit var dateBatteryText: TextView
    private lateinit var searchInput: EditText
    private lateinit var calcResultText: TextView
    private lateinit var appsContainer: ScrollView
    private lateinit var gridLayout: GridLayout
    private lateinit var listLayout: LinearLayout
    private lateinit var dockLayout: LinearLayout
    private lateinit var gestureDetector: GestureDetector

    private var allApps = mutableListOf<AppInfo>()
    private var isDarkMode = true
    private var isGridMode = true
    private var showLabels = true
    private var gridColumns = 4
    private var iconSizeDp = 52
    private var focusMode = false
    private var showHidden = false
    private var iconShape = "Default"
    private var labelSizeSp = 11
    private var labelStyle = "Normal"

    private val handler = Handler(Looper.getMainLooper())
    private val timeRunnable = object : Runnable {
        override fun run() {
            updateClockAndBattery()
            handler.postDelayed(this, 10000)
        }
    }

    private val distractionKeywords = listOf("instagram", "facebook", "youtube", "snapchat", "tiktok", "game", "freefire", "bgmi", "pubg")
    private val shapeOptions = arrayOf("Default", "Circle", "Squircle", "Rounded", "Square")
    private val fontOptions = arrayOf("Normal", "Bold", "Monospace", "Serif")

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("ProLauncherPrefs", Context.MODE_PRIVATE)
        loadSettings()

        gestureDetector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
                if (e1 == null) return false
                val diffY = e2.y - e1.y
                if (Math.abs(diffY) > 120 && Math.abs(velocityY) > 200) {
                    if (diffY > 0) {
                        expandNotificationShade()
                    } else {
                        searchInput.requestFocus()
                        rootLayout.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    }
                    return true
                }
                return false
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                rootLayout.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                Toast.makeText(this@MainActivity, "Double Tap: Screen lock needs Device Admin / Accessibility", Toast.LENGTH_SHORT).show()
                return true
            }
        })

        buildUI()
        loadInstalledApps()
        renderApps()
        renderDock()
        handler.post(timeRunnable)
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(timeRunnable)
    }

    private fun loadSettings() {
        isDarkMode = prefs.getBoolean("dark_mode", true)
        isGridMode = prefs.getBoolean("grid_mode", true)
        showLabels = prefs.getBoolean("show_labels", true)
        gridColumns = prefs.getInt("grid_columns", 4)
        iconSizeDp = prefs.getInt("icon_size", 52)
        focusMode = prefs.getBoolean("focus_mode", false)
        showHidden = prefs.getBoolean("show_hidden", false)
        iconShape = prefs.getString("icon_shape", "Default") ?: "Default"
        labelSizeSp = prefs.getInt("label_size", 11)
        labelStyle = prefs.getString("label_style", "Normal") ?: "Normal"
    }

    private fun saveSettings() {
        prefs.edit().apply {
            putBoolean("dark_mode", isDarkMode)
            putBoolean("grid_mode", isGridMode)
            putBoolean("show_labels", showLabels)
            putInt("grid_columns", gridColumns)
            putInt("icon_size", iconSizeDp)
            putBoolean("focus_mode", focusMode)
            putBoolean("show_hidden", showHidden)
            putString("icon_shape", iconShape)
            putInt("label_size", labelSizeSp)
            putString("label_style", labelStyle)
            apply()
        }
    }

    private fun getHiddenSet(): MutableSet<String> {
        return prefs.getStringSet("hidden_apps", mutableSetOf())?.toMutableSet() ?: mutableSetOf()
    }

    private fun getCustomName(pkg: String, default: String): String {
        return prefs.getString("rename_$pkg", default) ?: default
    }

    private fun dpToPx(dp: Int): Int {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp.toFloat(), resources.displayMetrics).toInt()
    }

    private fun getLabelTypeface(): Typeface {
        return when (labelStyle) {
            "Bold" -> Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            "Monospace" -> Typeface.MONOSPACE
            "Serif" -> Typeface.SERIF
            else -> Typeface.DEFAULT
        }
    }

    private fun applyIconShape(drawable: Drawable, sizePx: Int): Drawable {
        if (iconShape == "Default") return drawable

        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rect = RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat())
        val path = Path()

        when (iconShape) {
            "Circle" -> path.addOval(rect, Path.Direction.CW)
            "Squircle" -> path.addRoundRect(rect, sizePx * 0.32f, sizePx * 0.32f, Path.Direction.CW)
            "Rounded" -> path.addRoundRect(rect, sizePx * 0.18f, sizePx * 0.18f, Path.Direction.CW)
            "Square" -> path.addRect(rect, Path.Direction.CW)
        }

        paint.color = if (isDarkMode) Color.parseColor("#242424") else Color.parseColor("#E8E8E8")
        canvas.drawPath(path, paint)

        canvas.save()
        canvas.clipPath(path)
        val padding = (sizePx * 0.08f).toInt()
        drawable.setBounds(padding, padding, sizePx - padding, sizePx - padding)
        drawable.draw(canvas)
        canvas.restore()

        return BitmapDrawable(resources, bitmap)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildUI() {
        val bgColor = if (isDarkMode) Color.BLACK else Color.parseColor("#F5F5F5")
        val textColor = if (isDarkMode) Color.WHITE else Color.BLACK
        val subTextColor = if (isDarkMode) Color.parseColor("#AAAAAA") else Color.parseColor("#555555")
        val cardColor = if (isDarkMode) Color.parseColor("#1A1A1A") else Color.parseColor("#E0E0E0")

        rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bgColor)
            setPadding(dpToPx(16), dpToPx(24), dpToPx(16), dpToPx(12))
            setOnTouchListener { _, event ->
                gestureDetector.onTouchEvent(event)
                false
            }
        }

        headerLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dpToPx(12))
        }

        val clockBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        clockText = TextView(this).apply {
            setTextColor(textColor)
            textSize = 36f
            typeface = Typeface.create("sans-serif-light", Typeface.BOLD)
        }

        dateBatteryText = TextView(this).apply {
            setTextColor(subTextColor)
            textSize = 13f
        }
        clockBox.addView(clockText)
        clockBox.addView(dateBatteryText)

        val focusBtn = Button(this).apply {
            text = if (focusMode) "Focus ON" else "Focus"
            textSize = 11f
            setTextColor(if (focusMode) Color.BLACK else textColor)
            background = createPillDrawable(if (focusMode) Color.parseColor("#4CAF50") else cardColor)
            setPadding(dpToPx(12), dpToPx(4), dpToPx(12), dpToPx(4))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dpToPx(34)).apply {
                marginEnd = dpToPx(8)
            }
            setOnClickListener {
                focusMode = !focusMode
                saveSettings()
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                buildUI()
                renderApps(searchInput.text.toString())
                renderDock()
            }
        }

        val viewBtn = Button(this).apply {
            text = if (isGridMode) "List" else "Grid"
            textSize = 11f
            setTextColor(textColor)
            background = createPillDrawable(cardColor)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dpToPx(34)).apply {
                marginEnd = dpToPx(8)
            }
            setOnClickListener {
                isGridMode = !isGridMode
                saveSettings()
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                text = if (isGridMode) "List" else "Grid"
                renderApps(searchInput.text.toString())
            }
        }

        val settingsBtn = Button(this).apply {
            text = "⚙"
            textSize = 16f
            setTextColor(textColor)
            background = createPillDrawable(cardColor)
            layoutParams = LinearLayout.LayoutParams(dpToPx(40), dpToPx(34))
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                showSettingsDialog()
            }
        }

        headerLayout.addView(clockBox)
        headerLayout.addView(focusBtn)
        headerLayout.addView(viewBtn)
        headerLayout.addView(settingsBtn)
        rootLayout.addView(headerLayout)

        searchInput = EditText(this).apply {
            hint = "Search apps, calc (e.g. 45*12), or web..."
            setHintTextColor(subTextColor)
            setTextColor(textColor)
            textSize = 14f
            background = createPillDrawable(cardColor)
            setPadding(dpToPx(16), dpToPx(10), dpToPx(16), dpToPx(10))
            isSingleLine = true
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dpToPx(8)
            }
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) {
                    val q = s?.toString() ?: ""
                    handleCalculator(q)
                    renderApps(q)
                }
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            })
        }
        rootLayout.addView(searchInput)

        calcResultText = TextView(this).apply {
            visibility = View.GONE
            setTextColor(Color.parseColor("#4CAF50"))
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dpToPx(12), dpToPx(6), dpToPx(12), dpToPx(8))
        }
        rootLayout.addView(calcResultText)

        appsContainer = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            isVerticalScrollBarEnabled = false
        }

        val innerWrapper = FrameLayout(this)
        gridLayout = GridLayout(this).apply { columnCount = gridColumns }
        listLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        innerWrapper.addView(gridLayout)
        innerWrapper.addView(listLayout)
        appsContainer.addView(innerWrapper)
        rootLayout.addView(appsContainer)

        dockLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = createPillDrawable(cardColor)
            setPadding(dpToPx(8), dpToPx(8), dpToPx(8), dpToPx(8))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dpToPx(8)
            }
        }
        rootLayout.addView(dockLayout)

        setContentView(rootLayout)
        updateClockAndBattery()
    }

    private fun createPillDrawable(color: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpToPx(20).toFloat()
            setColor(color)
        }
    }

    private fun updateClockAndBattery() {
        val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        val dateFmt = SimpleDateFormat("EEE, dd MMM", Locale.getDefault())
        val now = Date()
        clockText.text = timeFmt.format(now)

        val bm = getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val batPct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val focusTag = if (focusMode) " • Focus Mode" else ""
        dateBatteryText.text = "${dateFmt.format(now)}  |  $batPct%$focusTag"
    }

    private fun handleCalculator(query: String) {
        val trimmed = query.trim()
        if (trimmed.matches(Regex("^[0-9.+\\-*/\\s]+$")) && trimmed.any { it in "+-*/" }) {
            try {
                val res = evalSimpleMath(trimmed)
                calcResultText.text = "= $res"
                calcResultText.visibility = View.VISIBLE
                return
            } catch (_: Exception) {}
        }
        calcResultText.visibility = View.GONE
    }

    private fun evalSimpleMath(expr: String): String {
        val clean = expr.replace(" ", "")
        val op = listOf('+', '-', '*', '/').firstOrNull { clean.contains(it) } ?: return ""
        val parts = clean.split(op)
        if (parts.size != 2) return ""
        val a = parts[0].toDouble()
        val b = parts[1].toDouble()
        val ans = when (op) {
            '+' -> a + b
            '-' -> a - b
            '*' -> a * b
            '/' -> if (b != 0.0) a / b else Double.NaN
            else -> 0.0
        }
        return if (ans % 1.0 == 0.0) ans.toLong().toString() else String.format("%.2f", ans)
    }

    private fun loadInstalledApps() {
        allApps.clear()
        val pm = packageManager
        val intent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveList = pm.queryIntentActivities(intent, 0)
        for (ri in resolveList) {
            val pkg = ri.activityInfo.packageName
            if (pkg == packageName) continue
            val origLabel = ri.loadLabel(pm).toString()
            val icon = ri.loadIcon(pm)
            allApps.add(AppInfo(origLabel, pkg, icon, getCustomName(pkg, origLabel)))
        }
        allApps.sortBy { it.displayLabel.lowercase(Locale.getDefault()) }
    }

    private fun renderApps(filter: String = "") {
        gridLayout.removeAllViews()
        listLayout.removeAllViews()
        gridLayout.columnCount = gridColumns

        val textColor = if (isDarkMode) Color.WHITE else Color.BLACK
        val hiddenSet = getHiddenSet()
        val q = filter.trim().lowercase(Locale.getDefault())
        val labelTf = getLabelTypeface()

        val filtered = allApps.filter { app ->
            val isHidden = hiddenSet.contains(app.packageName)
            if (isHidden && !showHidden) return@filter false
            if (focusMode && distractionKeywords.any { app.packageName.lowercase().contains(it) || app.displayLabel.lowercase().contains(it) }) {
                return@filter false
            }
            if (q.isNotEmpty()) {
                return@filter app.displayLabel.lowercase().contains(q)
            }
            true
        }

        if (isGridMode) {
            gridLayout.visibility = View.VISIBLE
            listLayout.visibility = View.GONE
            val iconPx = dpToPx(iconSizeDp)

            for (app in filtered) {
                val cell = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setPadding(dpToPx(4), dpToPx(10), dpToPx(4), dpToPx(10))
                    layoutParams = GridLayout.LayoutParams().apply {
                        width = 0
                        columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                    }
                    setOnClickListener { launchApp(app.packageName) }
                    setOnLongClickListener {
                        showAppActionsDialog(app)
                        true
                    }
                }

                val iv = ImageView(this).apply {
                    setImageDrawable(applyIconShape(app.icon, iconPx))
                    layoutParams = LinearLayout.LayoutParams(iconPx, iconPx)
                }
                cell.addView(iv)

                if (showLabels) {
                    val tv = TextView(this).apply {
                        text = app.displayLabel
                        setTextColor(textColor)
                        textSize = labelSizeSp.toFloat()
                        typeface = labelTf
                        maxLines = 1
                        gravity = Gravity.CENTER
                        setPadding(0, dpToPx(4), 0, 0)
                    }
                    cell.addView(tv)
                }
                gridLayout.addView(cell)
            }
        } else {
            gridLayout.visibility = View.GONE
            listLayout.visibility = View.VISIBLE
            val iconPx = dpToPx(36)

            for (app in filtered) {
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dpToPx(8), dpToPx(10), dpToPx(8), dpToPx(10))
                    setOnClickListener { launchApp(app.packageName) }
                    setOnLongClickListener {
                        showAppActionsDialog(app)
                        true
                    }
                }

                val iv = ImageView(this).apply {
                    setImageDrawable(applyIconShape(app.icon, iconPx))
                    layoutParams = LinearLayout.LayoutParams(iconPx, iconPx).apply {
                        marginEnd = dpToPx(12)
                    }
                }
                val tv = TextView(this).apply {
                    text = app.displayLabel
                    setTextColor(textColor)
                    textSize = (labelSizeSp + 4).toFloat()
                    typeface = labelTf
                }
                                row.addView(iv)
                row.addView(tv)
                listLayout.addView(row)
            }
        }

        if (q.isNotEmpty() && filtered.isEmpty()) {
            val webBtn = Button(this).apply {
                text = "Search \"$filter\" on Web"
                setOnClickListener {
                    val i = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=${Uri.encode(filter)}"))
                    startActivity(i)
                }
            }
            if (isGridMode) gridLayout.addView(webBtn) else listLayout.addView(webBtn)
        }
    }

    private fun renderDock() {
        dockLayout.removeAllViews()
        val dockApps = allApps.take(4)
        val dockIconPx = dpToPx(44)
        for (app in dockApps) {
            val iv = ImageView(this).apply {
                setImageDrawable(applyIconShape(app.icon, dockIconPx))
                layoutParams = LinearLayout.LayoutParams(0, dockIconPx, 1f)
                setPadding(dpToPx(8), 0, dpToPx(8), 0)
                setOnClickListener { launchApp(app.packageName) }
            }
            dockLayout.addView(iv)
        }
    }

    private fun launchApp(pkg: String) {
        rootLayout.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        val launchIntent = packageManager.getLaunchIntentForPackage(pkg)
        if (launchIntent != null) startActivity(launchIntent)
    }

    private fun showAppActionsDialog(app: AppInfo) {
        rootLayout.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        val hiddenSet = getHiddenSet()
        val isHidden = hiddenSet.contains(app.packageName)
        val options = arrayOf(
            "Rename App",
            if (isHidden) "Unhide App" else "Hide App",
            "App Info",
            "Uninstall"
        )
        AlertDialog.Builder(this)
            .setTitle(app.displayLabel)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showRenameDialog(app)
                    1 -> {
                        if (isHidden) hiddenSet.remove(app.packageName) else hiddenSet.add(app.packageName)
                        prefs.edit().putStringSet("hidden_apps", hiddenSet).apply()
                        renderApps(searchInput.text.toString())
                    }
                    2 -> {
                        val i = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.parse("package:${app.packageName}")
                        }
                        startActivity(i)
                    }
                    3 -> {
                        val i = Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.packageName}"))
                        startActivity(i)
                    }
                }
            }.show()
    }

    private fun showRenameDialog(app: AppInfo) {
        val input = EditText(this).apply { setText(app.displayLabel) }
        AlertDialog.Builder(this)
            .setTitle("Rename ${app.originalLabel}")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val newName = input.text.toString().trim().ifEmpty { app.originalLabel }
                prefs.edit().putString("rename_${app.packageName}", newName).apply()
                app.displayLabel = newName
                renderApps(searchInput.text.toString())
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showSettingsDialog() {
        val scroll = ScrollView(this)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpToPx(20), dpToPx(12), dpToPx(20), dpToPx(12))
        }
        scroll.addView(layout)

        val themeSwitch = Switch(this).apply {
            text = "AMOLED Dark Theme"
            isChecked = isDarkMode
            setOnCheckedChangeListener { _, checked -> isDarkMode = checked }
        }

        val labelSwitch = Switch(this).apply {
            text = "Show App Labels"
            isChecked = showLabels
            setOnCheckedChangeListener { _, checked -> showLabels = checked }
        }

        val hiddenSwitch = Switch(this).apply {
            text = "Show Hidden Apps"
            isChecked = showHidden
            setOnCheckedChangeListener { _, checked -> showHidden = checked }
        }

        val shapeLabel = TextView(this).apply {
            text = "Icon Shape"
            setPadding(0, dpToPx(10), 0, dpToPx(4))
            typeface = Typeface.DEFAULT_BOLD
        }
        val shapeSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, shapeOptions)
            setSelection(shapeOptions.indexOf(iconShape).coerceAtLeast(0))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                    iconShape = shapeOptions[pos]
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }

        val fontLabel = TextView(this).apply {
            text = "Label Font Style"
            setPadding(0, dpToPx(10), 0, dpToPx(4))
            typeface = Typeface.DEFAULT_BOLD
        }
        val fontSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, fontOptions)
            setSelection(fontOptions.indexOf(labelStyle).coerceAtLeast(0))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                    labelStyle = fontOptions[pos]
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }

        val labelSizeText = TextView(this).apply {
            text = "Label Text Size: ${labelSizeSp}sp"
            setPadding(0, dpToPx(10), 0, 0)
        }
        val labelSizeSeek = SeekBar(this).apply {
            max = 8
            progress = (labelSizeSp - 10).coerceIn(0, 8)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, f: Boolean) {
                    labelSizeSp = p + 10
                    labelSizeText.text = "Label Text Size: ${labelSizeSp}sp"
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }

        val colLabel = TextView(this).apply {
            text = "Grid Columns: $gridColumns"
            setPadding(0, dpToPx(10), 0, 0)
        }
        val colSeek = SeekBar(this).apply {
            max = 3
            progress = gridColumns - 3
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, f: Boolean) {
                    gridColumns = p + 3
                    colLabel.text = "Grid Columns: $gridColumns"
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }

        val sizeLabel = TextView(this).apply {
            text = "Icon Size: ${iconSizeDp}dp"
            setPadding(0, dpToPx(10), 0, 0)
        }
        val sizeSeek = SeekBar(this).apply {
            max = 60
            progress = iconSizeDp - 36
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, f: Boolean) {
                    iconSizeDp = p + 36
                    sizeLabel.text = "Icon Size: ${iconSizeDp}dp"
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }

        layout.addView(themeSwitch)
        layout.addView(labelSwitch)
        layout.addView(hiddenSwitch)
        layout.addView(shapeLabel)
        layout.addView(shapeSpinner)
        layout.addView(fontLabel)
        layout.addView(fontSpinner)
        layout.addView(labelSizeText)
        layout.addView(labelSizeSeek)
        layout.addView(colLabel)
        layout.addView(colSeek)
        layout.addView(sizeLabel)
        layout.addView(sizeSeek)

        AlertDialog.Builder(this)
            .setTitle("Launcher Settings")
            .setView(scroll)
            .setPositiveButton("Apply") { _, _ ->
                saveSettings()
                buildUI()
                renderApps(searchInput.text.toString())
                renderDock()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    @SuppressLint("WrongConstant")
    private fun expandNotificationShade() {
        try {
            val statusBarService = getSystemService("statusbar")
            val statusBarManager = Class.forName("android.app.StatusBarManager")
            val method = statusBarManager.getMethod("expandNotificationsPanel")
            method.invoke(statusBarService)
        } catch (_: Exception) {}
    }
}

