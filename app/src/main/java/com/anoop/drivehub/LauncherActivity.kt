package com.anoop.drivehub

import android.graphics.Color

import android.content.Intent
import android.os.*
import android.view.View
import android.widget.*
import android.view.MotionEvent
import androidx.activity.addCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.viewpager2.widget.ViewPager2
import androidx.fragment.app.Fragment
import androidx.viewpager2.adapter.FragmentStateAdapter
import com.google.android.material.tabs.TabLayout
import com.google.android.material.tabs.TabLayoutMediator
import java.text.SimpleDateFormat
import java.util.*

class LauncherActivity : AppCompatActivity() {

    lateinit var txtHour: TextView
    lateinit var txtMinute: TextView
    lateinit var txtDay: TextView
    lateinit var txtMonth: TextView

    lateinit var viewPager: ViewPager2
    lateinit var leftDock: LinearLayout
    lateinit var dockAppsContainer: LinearLayout
    lateinit var btnLock: ImageView

    var isLocked = false

    var fromBluetooth = false
    var goToHome = false
    var isEditMode = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        hideSystemUI()

        // 🔥 Force black background to avoid white flash
        window.setBackgroundDrawableResource(android.R.color.black)

        setContentView(R.layout.activity_main)

        // 🔥 Ensure no transition animation flash
        overridePendingTransition(0, 0)

        // 🔥 Keep first frame black until UI draws
        window.decorView.setBackgroundColor(Color.BLACK)


        txtHour = findViewById(R.id.txtHour)
        txtMinute = findViewById(R.id.txtMinute)
        txtDay = findViewById(R.id.txtDay)
        txtMonth = findViewById(R.id.txtMonth)

        viewPager = findViewById(R.id.viewPager)
        leftDock = findViewById(R.id.leftDock)
        dockAppsContainer = findViewById(R.id.dockAppsContainer)
        btnLock = findViewById(R.id.btnLock)

        val btnSettingsDock = findViewById<ImageView>(R.id.btnSettingsDock)

        btnSettingsDock.setOnClickListener {

            // 🔥 small press animation
            btnSettingsDock.animate()
                .scaleX(0.8f)
                .scaleY(0.8f)
                .setDuration(100)
                .withEndAction {

                    btnSettingsDock.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(100)
                        .start()

                    // open settings screen
                    val intent = Intent(this, SettingsActivity::class.java)
                    startActivity(intent)
                }
                .start()
        }

        val blur = findViewById<View>(R.id.homeBlur)

        blur?.animate()
            ?.alpha(0f)
            ?.setDuration(600)
            ?.setStartDelay(100)
            ?.start()

        val fragments = listOf(
            AppsFragment(),
            HomeFragment(),
            BluetoothFragment()
        )

        onBackPressedDispatcher.addCallback(this) {
            if (viewPager.currentItem != 1) {
                viewPager.setCurrentItem(1, false)
            } else {
                finish()
            }
        }

        viewPager.adapter = object : FragmentStateAdapter(this) {
            override fun getItemCount(): Int = fragments.size
            override fun createFragment(position: Int): Fragment = fragments[position]
        }

        viewPager.offscreenPageLimit = 3
        viewPager.setCurrentItem(1, true)

        // 🔒 LOCK BUTTON (LEFT DOCK) with animation
        btnLock.setOnClickListener {

            isLocked = !isLocked

            btnLock.animate()
                .alpha(0f)
                .scaleX(0.7f)
                .scaleY(0.7f)
                .setDuration(120)
                .withEndAction {

                    if (isLocked) {
                        viewPager.isUserInputEnabled = false
                        btnLock.setImageResource(R.drawable.ic_lock)
                        Toast.makeText(this, "Home Locked", Toast.LENGTH_SHORT).show()
                    } else {
                        viewPager.isUserInputEnabled = true
                        btnLock.setImageResource(R.drawable.ic_unlock)
                        Toast.makeText(this, "Home Unlocked", Toast.LENGTH_SHORT).show()
                    }

                    btnLock.animate()
                        .alpha(1f)
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(150)
                        .start()
                }
                .start()
        }

        val tabDots = findViewById<TabLayout>(R.id.tabDots)
        tabDots?.let { tabs ->
            TabLayoutMediator(tabs, viewPager) { tab, _ ->
                tab.setCustomView(R.layout.dot_layout)
            }.attach()
        }

        tabDots?.let { tabs ->

            tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {

                override fun onTabSelected(tab: TabLayout.Tab) {

                    val selectedIndex = tab.position

                    for (i in 0 until tabs.tabCount) {
                        val otherTab = tabs.getTabAt(i)
                        val v = otherTab?.view ?: continue

                        val distance = kotlin.math.abs(i - selectedIndex)

                        // 🔥 scale logic based on distance
                        val scale = when (distance) {
                            0 -> 1.3f   // selected
                            1 -> 1.0f   // middle
                            else -> 0.75f // far
                        }

                        val alpha = when (distance) {
                            0 -> 1f
                            1 -> 0.7f
                            else -> 0.4f
                        }

                        val z = if (distance == 0) 20f else 0f

                        v.animate()
                            .scaleX(scale)
                            .scaleY(scale)
                            .alpha(alpha)
                            .translationZ(z)
                            .setDuration(200)
                            .start()
                    }
                }

                override fun onTabUnselected(tab: TabLayout.Tab) {
                    val v = tab.view
                    v.animate()
                        .scaleX(0.85f)
                        .scaleY(0.85f)
                        .alpha(0.5f)
                        .translationZ(0f)
                        .setDuration(200)
                        .start()
                }

                override fun onTabReselected(tab: TabLayout.Tab) {}
            })

            // set initial selected dot scale
            tabs.getTabAt(tabs.selectedTabPosition)?.view?.apply {
                scaleX = 1.3f
                scaleY = 1.3f
                alpha = 1f
                translationZ = 20f
            }
        }

        startClock()
        loadDockApps()

        // Enable adding apps by long pressing empty dock area
        leftDock.isLongClickable = true
        leftDock.setOnLongClickListener {
            if (!isEditMode) {
                showAppPicker()
            } else {
                exitEditMode()
            }
            true
        }

        // (Removed leftDock long click logic that toggled HomeFragment edit mode)
    }

    // ✅ USED BY HomeFragment
    fun setSwipeEnabled(enabled: Boolean) {
        viewPager.isUserInputEnabled = enabled
    }

    private fun hideSystemUI() {

        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)

        val controller = androidx.core.view.WindowCompat.getInsetsController(
            window,
            window.decorView
        )

        controller?.let {
            it.hide(
                androidx.core.view.WindowInsetsCompat.Type.statusBars() or
                        androidx.core.view.WindowInsetsCompat.Type.navigationBars()
            )
            it.systemBarsBehavior =
                androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    override fun onResume() {
        super.onResume()

        hideSystemUI()

        try {
            val intent = Intent("android.intent.action.MEDIA_BUTTON")
            intent.putExtra(
                "android.intent.extra.KEY_EVENT",
                android.view.KeyEvent(
                    android.view.KeyEvent.ACTION_DOWN,
                    android.view.KeyEvent.KEYCODE_MEDIA_PLAY
                )
            )
            sendBroadcast(intent)
        } catch (e: Exception) {
            e.printStackTrace()
        }

        if (fromBluetooth) {
            viewPager.setCurrentItem(1, false)
            fromBluetooth = false
            return
        }

        if (goToHome) {
            viewPager.setCurrentItem(1, false)
            goToHome = false
        }
    }

    override fun onPause() {
        super.onPause()
        goToHome = true
    }

    fun showAppPicker() {
        val pm = packageManager
        val intent = Intent(Intent.ACTION_MAIN, null)
        intent.addCategory(Intent.CATEGORY_LAUNCHER)

        val apps = pm.queryIntentActivities(intent, 0)
        val names = apps.map { it.loadLabel(pm).toString() }

        android.app.AlertDialog.Builder(this)
            .setTitle("Select App")
            .setItems(names.toTypedArray()) { _, which ->
                val pkg = apps[which].activityInfo.packageName
                saveDockApp(pkg)
                loadDockApps()
            }
            .show()
    }

    fun saveDockApp(pkg: String) {
        val prefs = getSharedPreferences("dock_apps", MODE_PRIVATE)
        val current = prefs.getString("apps_order", "") ?: ""
        val list = if (current.isEmpty()) mutableListOf() else current.split(",").toMutableList()
        if (!list.contains(pkg)) list.add(pkg)
        prefs.edit().putString("apps_order", list.joinToString(",")).apply()
    }

    fun enterEditMode() {
        isEditMode = true
        loadDockApps()
    }

    fun exitEditMode() {
        isEditMode = false
        loadDockApps()
    }

    fun loadDockApps() {

        try {

            val prefs = getSharedPreferences("dock_apps", MODE_PRIVATE)
            val ordered = prefs.getString("apps_order", "") ?: ""
            val savedList: List<String> =
                if (ordered.isNotEmpty()) ordered.split(",")
                else (prefs.getStringSet("apps", null)?.toList() ?: emptyList())

            val pm = packageManager

            leftDock.post {

                // 🔥 remove all dynamic app views from dockAppsContainer
                dockAppsContainer.removeAllViews()

                for (pkg in savedList) {
                    try {
                        if (pkg.isNullOrEmpty()) continue

                        val icon = try {
                            pm.getApplicationIcon(pkg)
                        } catch (e: Exception) {
                            continue
                        }

                        val img = ImageView(this)
                        img.layoutParams = LinearLayout.LayoutParams(36.dp(), 36.dp()).apply {
                            topMargin = 8.dp()
                            gravity = android.view.Gravity.CENTER_HORIZONTAL
                        }

                        img.setImageDrawable(icon)
                        img.tag = pkg

                        img.setOnClickListener {
                            try {
                                val intent = pm.getLaunchIntentForPackage(pkg)

                                if (intent != null) {
                                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    startActivity(intent)
                                } else {
                                    // 🔥 fallback for launcher apps
                                    val mainIntent = Intent(Intent.ACTION_MAIN, null)
                                    mainIntent.addCategory(Intent.CATEGORY_LAUNCHER)

                                    val resolveList = pm.queryIntentActivities(mainIntent, 0)

                                    for (info in resolveList) {
                                        if (info.activityInfo.packageName == pkg) {
                                            val launchIntent = Intent(Intent.ACTION_MAIN)
                                            launchIntent.addCategory(Intent.CATEGORY_LAUNCHER)
                                            launchIntent.setClassName(
                                                info.activityInfo.packageName,
                                                info.activityInfo.name
                                            )
                                            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            startActivity(launchIntent)
                                            break
                                        }
                                    }
                                }

                            } catch (e: Exception) {
                                Toast.makeText(this, "App cannot be opened", Toast.LENGTH_SHORT).show()
                            }
                        }

                        img.setOnTouchListener(object : View.OnTouchListener {
                            var startY = 0f
                            var dragging = false

                            override fun onTouch(v: View, event: MotionEvent): Boolean {
                                if (!isEditMode) return false

                                when (event.action) {
                                    MotionEvent.ACTION_DOWN -> {
                                        startY = event.rawY
                                        dragging = true
                                        v.parent.requestDisallowInterceptTouchEvent(true)
                                        return true
                                    }
                                    MotionEvent.ACTION_MOVE -> {
                                        val dy = event.rawY - startY
                                        val dx = event.rawX - v.width / 2

                                        v.translationY = dy
                                        v.translationX = dx

                                        // find target index based on current Y
                                        val parent = dockAppsContainer
                                        val currentIndex = parent.indexOfChild(v)
                                        for (i in 0 until parent.childCount) {
                                            val other = parent.getChildAt(i)
                                            if (other == v) continue
                                            val mid = other.y + other.height / 2
                                            if (v.y + dy < mid && i < currentIndex) {
                                                parent.removeView(v)
                                                parent.addView(v, i)
                                                break
                                            } else if (v.y + dy > mid && i > currentIndex) {
                                                parent.removeView(v)
                                                parent.addView(v, i)
                                                break
                                            }
                                        }
                                        return true
                                    }
                                    MotionEvent.ACTION_UP,
                                    MotionEvent.ACTION_CANCEL -> {
                                        val parent = dockAppsContainer

                                        // 🔥 if dragged outside right side → remove
                                        if (v.x > parent.width + 50) {

                                            v.animate()
                                                .scaleX(0f)
                                                .scaleY(0f)
                                                .alpha(0f)
                                                .setDuration(200)
                                                .withEndAction {

                                                    val pkg = v.tag as? String
                                                    if (!pkg.isNullOrEmpty()) {
                                                        val prefs = getSharedPreferences("dock_apps", MODE_PRIVATE)
                                                        val current = prefs.getString("apps_order", "") ?: ""
                                                        val list = if (current.isEmpty()) mutableListOf() else current.split(",").toMutableList()
                                                        list.remove(pkg)
                                                        prefs.edit().putString("apps_order", list.joinToString(",")).apply()
                                                    }

                                                    loadDockApps()
                                                }
                                                .start()

                                        } else {
                                            v.animate()
                                                .translationY(0f)
                                                .translationX(0f)
                                                .setDuration(150)
                                                .start()

                                            saveOrderFromViews()
                                        }

                                        dragging = false
                                        return true
                                    }
                                }
                                return false
                            }
                        })

                        img.setOnLongClickListener {

                            if (!isEditMode) {
                                enterEditMode()
                                return@setOnLongClickListener true
                            }

                            // 🔥 bounce + remove ONLY in edit mode
                            img.animate()
                                .scaleX(1.2f)
                                .scaleY(1.2f)
                                .setDuration(120)
                                .withEndAction {

                                    img.animate()
                                        .scaleX(1f)
                                        .scaleY(1f)
                                        .setDuration(120)
                                        .withEndAction {

                                            img.animate()
                                                .scaleX(0f)
                                                .scaleY(0f)
                                                .alpha(0f)
                                                .setDuration(200)
                                                .withEndAction {

                                                    val prefs = getSharedPreferences("dock_apps", MODE_PRIVATE)
                                                    val current = prefs.getString("apps_order", "") ?: ""
                                                    val list = if (current.isEmpty()) mutableListOf() else current.split(",").toMutableList()
                                                    list.remove(pkg)
                                                    prefs.edit().putString("apps_order", list.joinToString(",")).apply()

                                                    loadDockApps()
                                                }
                                                .start()
                                        }
                                        .start()
                                }
                                .start()

                            true
                        }

                        dockAppsContainer.addView(img)

                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            }

        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
    fun startClock() {
        val handler = Handler(Looper.getMainLooper())

        handler.post(object : Runnable {
            override fun run() {
                val cal = Calendar.getInstance()

                txtHour.text = String.format("%02d", cal.get(Calendar.HOUR_OF_DAY))
                txtMinute.text = String.format("%02d", cal.get(Calendar.MINUTE))
                txtDay.text = cal.get(Calendar.DAY_OF_MONTH).toString()
                txtMonth.text =
                    SimpleDateFormat("MMM", Locale.getDefault()).format(cal.time)

                handler.postDelayed(this, 60000)
            }
        })
    }

    fun Int.dp(): Int {
        return (this * resources.displayMetrics.density).toInt()
    }

    fun saveOrderFromViews() {
        val prefs = getSharedPreferences("dock_apps", MODE_PRIVATE)
        val list = mutableListOf<String>()
        for (i in 0 until dockAppsContainer.childCount) {
            val v = dockAppsContainer.getChildAt(i)
            val tag = v.tag as? String
            if (!tag.isNullOrEmpty()) list.add(tag)
        }
        prefs.edit().putString("apps_order", list.joinToString(",")).apply()
    }
    // Function to open an app given package and class name
    fun openApp(pkg: String, cls: String) {
        try {
            val pm = packageManager

            // Try normal launch first (same as dock)
            val intent = pm.getLaunchIntentForPackage(pkg)

            if (intent != null) {
                startActivity(intent)
            } else {
                // fallback using component
                val launchIntent = Intent(Intent.ACTION_MAIN)
                launchIntent.addCategory(Intent.CATEGORY_LAUNCHER)
                launchIntent.component = android.content.ComponentName(pkg, cls)

                startActivity(launchIntent)
            }

        } catch (e: Exception) {
            Toast.makeText(this, "App cannot be opened", Toast.LENGTH_SHORT).show()
            e.printStackTrace()
        }
    }
}