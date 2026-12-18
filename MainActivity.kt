package com.diamond.livetv

import android.content.SharedPreferences
import android.app.PictureInPictureParams
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.os.Build
import android.util.Rational
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.*

class MainActivity : AppCompatActivity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var repo: PlaylistRepository
    private lateinit var favorites: FavoritesStore
    private lateinit var prefs: SharedPreferences

    private var player: ExoPlayer? = null
    private lateinit var root: LinearLayout
    private lateinit var header: LinearLayout
    private lateinit var playerContainer: FrameLayout
    private lateinit var playerView: PlayerView
    private lateinit var overlay: View
    private lateinit var btnPlayBig: Button
    private lateinit var btnPlay: Button
    private lateinit var btnBack10: Button
    private lateinit var btnFwd10: Button
    private lateinit var btnPrevCh: Button
    private lateinit var btnNextCh: Button
    private lateinit var btnMute: Button
    private lateinit var btnFs: Button
    private lateinit var seekBar: SeekBar
    private lateinit var posText: TextView
    private lateinit var durText: TextView
    private lateinit var title: TextView
    private lateinit var controlsScroll: HorizontalScrollView
    private lateinit var filtersRow: LinearLayout
    private lateinit var tabsScroll: HorizontalScrollView
    private lateinit var status: TextView
    private lateinit var recycler: RecyclerView
    private lateinit var search: EditText
    private lateinit var spinner: Spinner
    private lateinit var reloadBtn: Button
    private lateinit var fullscreenBtn: Button
    private lateinit var channelAdapter: ChannelAdapter

    private val tabButtons = mutableMapOf<String, Button>()
    private val countrySpinnerNames = mutableListOf<String>()

    private var defaultPool = listOf<Channel>()
    private var allChannels = listOf<Channel>()
    private var visibleChannels = listOf<Channel>()
    private var currentUrl: String? = null
    private var currentName: String = ""
    private var section = "All"
    private var favoritesOnly = false
    private var activeSourceName = "All sources"
    private var selectedCountryName: String? = null
    private var suppressSpinner = false
    private var searchJob: Job? = null
    private var defaultsJob: Job? = null
    private var sourceJob: Job? = null
    private var isFullscreen = false
    private var isMuted = false
    private var dragging = false
    private var basePad = intArrayOf(0, 0, 0, 0)

    private val uiHandler = Handler(Looper.getMainLooper())

    private val hideRunnable = Runnable {
        if (player?.isPlaying == true) overlay.visibility = View.GONE
    }

    private val progressRunnable = object : Runnable {
        override fun run() {
            updateProgress()
            uiHandler.postDelayed(this, 500)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.statusBarColor = Color.rgb(9, 9, 20)
        window.navigationBarColor = Color.rgb(9, 9, 20)

        repo = PlaylistRepository(this)
        favorites = FavoritesStore(this)
        prefs = getSharedPreferences("app", MODE_PRIVATE)

        buildUi()
        setupPlayer()
        initialLoad()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun text(value: String, size: Float, color: Int = Color.WHITE): TextView =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
        }

    private fun actionButton(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        textSize = 10f
        isAllCaps = false
        setTextColor(Color.WHITE)
        background = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFF493477.toInt(), 0xFF242A50.toInt())
        ).apply { cornerRadius = dp(13).toFloat(); setStroke(dp(1), 0x557E70C9) }
        elevation = dp(4).toFloat()
        setPadding(dp(10), 0, dp(10), 0)
        minHeight = dp(40)
        minWidth = 0
        setOnClickListener { action() }
    }

    private fun styleTab(b: Button, selected: Boolean) {
        b.setBackgroundTintList(
            ColorStateList.valueOf((if (selected) 0xFFF4C76B else 0xFF34264F).toInt())
        )
        b.setTextColor(if (selected) 0xFF1A1330.toInt() else Color.WHITE)
    }

    private fun buildUi() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFF090B18.toInt(), 0xFF17142D.toInt(), 0xFF090B18.toInt())
        )
        }
        basePad = intArrayOf(dp(12), dp(8), dp(12), dp(8))
        root.setPadding(basePad[0], basePad[1], basePad[2], basePad[3])
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(basePad[0], basePad[1] + bars.top, basePad[2], basePad[3] + bars.bottom)
            insets
        }

        header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF33245B.toInt(), 0xFF151D3B.toInt())
            ).apply { cornerRadius = dp(18).toFloat(); setStroke(dp(1), 0x66BDA7FF) }
            elevation = dp(8).toFloat()
        }
        header.addView(text("DIAMOND LIVE TV PRO", 22f, Color.rgb(244, 199, 107)))
        header.addView(text("Public free-to-air streams • Premium player", 11f, 0xFFB7B2C8.toInt()))
        root.addView(header)

        playerView = PlayerView(this).apply {
            useController = false
            keepScreenOn = true
            setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
        }
        playerContainer = FrameLayout(this).apply {
            keepScreenOn = true
            setBackgroundColor(Color.BLACK)
        }
        playerContainer.addView(playerView, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        overlay = layoutInflater.inflate(R.layout.view_player_overlay, playerContainer, false)
        playerContainer.addView(overlay, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        root.addView(playerContainer, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(220)
        ).apply {
            topMargin = dp(10)
            bottomMargin = dp(6)
        })

        btnPlayBig = overlay.findViewById(R.id.btnPlayBig)
        btnPlay = overlay.findViewById(R.id.btnPlay)
        btnBack10 = overlay.findViewById(R.id.btnBack10)
        btnFwd10 = overlay.findViewById(R.id.btnFwd10)
        btnPrevCh = overlay.findViewById(R.id.btnPrevCh)
        btnNextCh = overlay.findViewById(R.id.btnNextCh)
        btnMute = overlay.findViewById(R.id.btnMute)
        btnFs = overlay.findViewById(R.id.btnFs)
        seekBar = overlay.findViewById(R.id.seekBar)
        posText = overlay.findViewById(R.id.posText)
        durText = overlay.findViewById(R.id.durText)

        playerView.setOnTouchListener { _, ev ->
            if (ev.action == MotionEvent.ACTION_UP) toggleOverlay()
            true
        }
        overlay.setOnClickListener {
            if (player?.isPlaying == true) hideOverlay()
        }
        btnPlayBig.setOnClickListener { togglePlay() }
        btnPlay.setOnClickListener { togglePlay() }
        btnBack10.setOnClickListener { seekBy(-10_000L) }
        btnFwd10.setOnClickListener { seekBy(10_000L) }
        btnPrevCh.setOnClickListener { playRelative(-1) }
        btnNextCh.setOnClickListener { playRelative(1) }
        btnMute.setOnClickListener { toggleMute() }
        btnFs.setOnClickListener { toggleFullscreen() }

        seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) posText.text = fmt(progress.toLong())
            }

            override fun onStartTrackingTouch(sb: SeekBar?) {
                dragging = true
                uiHandler.removeCallbacks(hideRunnable)
            }

            override fun onStopTrackingTouch(sb: SeekBar?) {
                dragging = false
                val target = (sb?.progress ?: 0).toLong()
                player?.seekTo(target)
                posText.text = fmt(target)
                scheduleHide()
            }
        })

        title = text("Select a channel to start watching", 14f, Color.WHITE)
        title.setPadding(dp(2), dp(4), dp(2), dp(4))
        root.addView(title)

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        controls.addView(actionButton("◀ Prev") { playRelative(-1) })
        controls.addView(actionButton("Next ▶") { playRelative(1) })
        controls.addView(actionButton("Retry") { retryCurrent() })
        controls.addView(actionButton("▣ PiP") { enterPictureInPicture() })
        controls.addView(actionButton("Resume") { resumeLast() })
        fullscreenBtn = actionButton("⛶ Fullscreen") { toggleFullscreen() }
        controls.addView(fullscreenBtn)
        controlsScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
        }
        controlsScroll.addView(controls)
        root.addView(controlsScroll)

        // separate section tabs
        val tabs = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        listOf(
            "All", "India", "Countries", "Hindi", "Hindi Movies",
            "Hollywood", "News", "Sports", "Music", "Movies", "Radio", "Favorites"
        ).forEach { label ->
            val b = actionButton(label) { selectSection(label) }
            tabButtons[label] = b
            if (label == "All") styleTab(b, true)
            tabs.addView(b)
        }
        tabsScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
        }
        tabsScroll.addView(tabs)
        root.addView(tabsScroll)

        // country selector + reload
        filtersRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, 0)
        }
        countrySpinnerNames.add("Select country…")
        repo.countrySources.forEach { countrySpinnerNames.add(it.name) }
        countrySpinnerNames.add("Worldwide (all)")
        val spAdapter = object : ArrayAdapter<String>(
            this@MainActivity,
            android.R.layout.simple_spinner_item,
            countrySpinnerNames
        ) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val v = super.getView(position, convertView, parent) as TextView
                v.setTextColor(Color.WHITE)
                v.textSize = 12f
                return v
            }

            override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View {
                val v = super.getDropDownView(position, convertView, parent) as TextView
                v.setTextColor(Color.WHITE)
                v.setBackgroundColor(0xFF201C31.toInt())
                v.textSize = 13f
                return v
            }
        }
        spAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinner = Spinner(this).apply {
            adapter = spAdapter
            setBackgroundColor(0xFF201C31.toInt())
            layoutParams = LinearLayout.LayoutParams(dp(150), dp(42))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    if (suppressSpinner || pos <= 0) return
                    val label = countrySpinnerNames[pos]
                    val srcName = if (label.startsWith("Worldwide")) "Worldwide" else label
                    selectedCountryName = srcName
                    section = "Countries"
                    favoritesOnly = false
                    tabButtons.forEach { (k, b) -> styleTab(b, k == "Countries") }
                    loadSourceAndShow(srcName)
                }

                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
        }
        filtersRow.addView(spinner)

        reloadBtn = actionButton("↻ Reload") { reload() }
        filtersRow.addView(reloadBtn)
        root.addView(filtersRow)

        search = EditText(this).apply {
            hint = "Search channels..."
            setHintTextColor(0xFF9993AA.toInt())
            setTextColor(Color.WHITE)
            textSize = 14f
            setSingleLine(true)
            setPadding(dp(12), 0, dp(12), 0)
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(0xFF292044.toInt(), 0xFF171A31.toInt())
            ).apply { cornerRadius = dp(14).toFloat(); setStroke(dp(1), 0x557F6DCE) }
            elevation = dp(3).toFloat()
            addTextChangedListener(SimpleTextWatcher {
                searchJob?.cancel()
                searchJob = scope.launch {
                    delay(300)
                    applyFilters()
                }
            })
        }
        root.addView(search, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(44)
        ).apply { topMargin = dp(6) })

        status = text("Loading free public playlists...", 12f, 0xFFB7B2C8.toInt())
        status.setPadding(dp(2), dp(6), dp(2), dp(6))
        root.addView(status)

        channelAdapter = ChannelAdapter(
            onClick = { playChannel(it) },
            onToggleFavorite = { toggleFavorite(it) },
            isFavorite = { favorites.contains(it) },
            currentUrl = { currentUrl }
        )
        recycler = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = channelAdapter
            clipToPadding = false
        }
        root.addView(recycler, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        setContentView(root)
    }

    private fun setupPlayer() {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36")
            .setConnectTimeoutMs(15000)
            .setReadTimeoutMs(20000)
            .setAllowCrossProtocolRedirects(true)
        val p = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(httpFactory))
            .build()
        player = p
        playerView.player = p
        p.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                status.text = "Playback error: " + error.errorCodeName
                updatePlayButton()
                Snackbar.make(root, "Playback failed: " + error.errorCodeName, Snackbar.LENGTH_LONG)
                    .setAction("Retry") { retryCurrent() }
                    .show()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> status.text = "Buffering…"
                    Player.STATE_READY -> status.text = "Playing: $currentName"
                    Player.STATE_ENDED -> {
                        status.text = "Stream ended"
                        overlay.visibility = View.VISIBLE
                    }
                }
                updatePlayButton()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                updatePlayButton()
                if (isPlaying) {
                    showOverlay()
                } else {
                    overlay.visibility = View.VISIBLE
                    uiHandler.removeCallbacks(hideRunnable)
                }
            }
        })
    }

    private fun updatePlayButton() {
        val playing = player?.isPlaying == true
        val icon = if (playing) "⏸" else "▶"
        if (this::btnPlay.isInitialized) btnPlay.text = icon
        if (this::btnPlayBig.isInitialized) btnPlayBig.text = icon
    }

    private fun togglePlay() {
        val p = player ?: return
        if (p.isPlaying) {
            p.pause()
        } else {
            if (p.playbackState == Player.STATE_IDLE || p.playbackState == Player.STATE_ENDED) {
                retryCurrent()
            } else {
                p.play()
            }
        }
        updatePlayButton()
        scheduleHide()
    }

    private fun seekBy(deltaMs: Long) {
        val p = player ?: return
        val dur = p.duration
        var target = p.currentPosition + deltaMs
        if (dur > 0 && dur != C.TIME_UNSET) target = target.coerceIn(0L, dur)
        if (target < 0) target = 0
        p.seekTo(target)
        posText.text = fmt(target)
        showOverlay()
    }

    private fun toggleMute() {
        isMuted = !isMuted
        player?.volume = if (isMuted) 0f else 1f
        btnMute.text = if (isMuted) "🔇" else "🔊"
        showOverlay()
    }

    private fun toggleOverlay() {
        if (overlay.visibility == View.VISIBLE) hideOverlay() else showOverlay()
    }

    private fun showOverlay() {
        if (!this::overlay.isInitialized) return
        overlay.visibility = View.VISIBLE
        scheduleHide()
    }

    private fun hideOverlay() {
        if (!this::overlay.isInitialized) return
        overlay.visibility = View.GONE
        uiHandler.removeCallbacks(hideRunnable)
    }

    private fun scheduleHide() {
        uiHandler.removeCallbacks(hideRunnable)
        if (player?.isPlaying == true) uiHandler.postDelayed(hideRunnable, 3500)
    }

    private fun updateProgress() {
        val p = player ?: return
        val dur = p.duration
        val pos = p.currentPosition
        if (!dragging) {
            if (dur > 0 && dur != C.TIME_UNSET) {
                seekBar.max = dur.toInt()
                seekBar.progress = pos.coerceIn(0L, dur).toInt()
            }
            posText.text = fmt(pos)
        }
        durText.text = if (dur > 0 && dur != C.TIME_UNSET) fmt(dur) else "--:--"
    }

    private fun fmt(ms: Long): String {
        val total = (ms / 1000).coerceAtLeast(0)
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) String.format("%d:%02d:%02d", h, m, s)
        else String.format("%02d:%02d", m, s)
    }

    private fun initialLoad() {
        val cached = repo.readDefaultsCache()
        if (cached.isNotEmpty()) {
            defaultPool = cached
            allChannels = cached
            status.text = cached.size.toString() + " channels (cached) • Refreshing…"
            applyFilters()
            restoreLastTitle()
        } else {
            status.text = "Loading playlists…"
        }
        refreshDefaults()
    }

    private fun refreshDefaults() {
        if (defaultsJob?.isActive == true) return
        reloadBtn.isEnabled = false
        defaultsJob = scope.launch {
            val loaded = repo.refreshDefaults { name, count ->
                status.text = "Loaded " + name + " • " + count + " channels"
            }
            reloadBtn.isEnabled = true
            if (loaded.isNotEmpty()) {
                defaultPool = loaded
                if (section == "All" || section == "Favorites") {
                    allChannels = loaded
                    applyFilters()
                    restoreLastTitle()
                }
            } else if (defaultPool.isEmpty()) {
                status.text = "Could not load playlists. Check internet & tap Reload."
            } else {
                status.text = defaultPool.size.toString() + " channels (cached) • Refresh failed"
            }
        }
    }

    private fun selectSection(label: String) {
        if (!this::channelAdapter.isInitialized) return
        section = label
        favoritesOnly = (label == "Favorites")
        tabButtons.forEach { (k, b) -> styleTab(b, k == label) }
        when (label) {
            "All" -> {
                activeSourceName = "All sources"
                sourceJob?.cancel()
                allChannels = defaultPool
                applyFilters()
                if (defaultPool.isEmpty()) refreshDefaults()
            }
            "Favorites" -> {
                activeSourceName = "All sources"
                sourceJob?.cancel()
                allChannels = defaultPool
                applyFilters()
            }
            "Countries" -> {
                val country = selectedCountryName ?: "United States"
                selectedCountryName = country
                setSpinnerTo(if (country == "Worldwide") "Worldwide (all)" else country)
                loadSourceAndShow(country)
            }
            "India" -> loadSourceAndShow("India")
            "Hindi" -> loadSourceAndShow("Hindi")
            "Hindi Movies" -> loadSourceAndShow("Hindi Movies")
            "Hollywood" -> loadSourceAndShow("Hollywood Movies")
            else -> loadSourceAndShow(label)
        }
    }

    private fun setSpinnerTo(name: String) {
        val idx = countrySpinnerNames.indexOf(name)
        if (idx < 0) return
        if (spinner.selectedItemPosition == idx) return
        suppressSpinner = true
        spinner.setSelection(idx)
        uiHandler.post { suppressSpinner = false }
    }

    private fun loadSourceAndShow(name: String) {
        val src = repo.find(name) ?: run {
            status.text = "Unknown source: " + name
            return
        }
        favoritesOnly = false
        activeSourceName = src.name
        sourceJob?.cancel()
        val cached = repo.readCache(src)
        allChannels = cached
        applyFilters()
        reloadBtn.isEnabled = false
        sourceJob = scope.launch {
            val loaded = repo.loadSource(src, preferNetwork = true) { _, count ->
                if (activeSourceName == src.name) status.text = src.name + " • " + count + " channels"
            }
            reloadBtn.isEnabled = true
            if (activeSourceName != src.name) return@launch
            if (loaded.isNotEmpty()) {
                allChannels = loaded
                applyFilters()
                restoreLastTitle()
            } else if (allChannels.isEmpty()) {
                status.text = "No channels found for " + src.name
            } else {
                status.text = src.name + " • offline (cached)"
            }
        }
    }

    private fun reload() {
        if (section == "All" || section == "Favorites") {
            refreshDefaults()
            return
        }
        val src = repo.find(activeSourceName) ?: return
        loadSourceAndShow(src.name)
    }

    private fun applyFilters() {
        if (!this::channelAdapter.isInitialized) return
        val q = search.text?.toString()?.trim().orEmpty()
        visibleChannels = allChannels.filter { c ->
            val queryOk = q.isBlank() ||
                c.name.contains(q, true) ||
                c.group.contains(q, true) ||
                c.source.contains(q, true)
            val favOk = !favoritesOnly || favorites.contains(c.url)
            queryOk && favOk
        }
        channelAdapter.setItems(visibleChannels)
        status.text = if (allChannels.isEmpty()) {
            when (section) {
                "All" -> "Loading public playlists…"
                "Favorites" -> "No favorites yet — list me ★ dabao"
                "Countries" -> "Loading " + activeSourceName + "…"
                else -> "Loading " + section + "…"
            }
        } else {
            visibleChannels.size.toString() + " / " + allChannels.size + " channels"
        }
    }

    private fun playChannel(channel: Channel) {
        currentUrl = channel.url
        currentName = channel.name
        title.text = "▶ " + channel.name
        prefs.edit().putString("last_url", channel.url).putString("last_name", channel.name).apply()
        val p = player ?: return
        try {
            p.stop()
            p.setMediaItem(MediaItem.fromUri(channel.url))
            p.prepare()
            p.playWhenReady = true
        } catch (e: Exception) {
            status.text = "Cannot play: " + (e.message ?: "stream error")
            Snackbar.make(root, "Cannot play this channel", Snackbar.LENGTH_LONG)
                .setAction("Retry") { retryCurrent() }
                .show()
        }
        overlay.visibility = View.VISIBLE
        showOverlay()
        channelAdapter.notifyDataSetChanged()
    }

    private fun retryCurrent() {
        val url = currentUrl ?: return
        val ch = visibleChannels.firstOrNull { it.url == url }
            ?: allChannels.firstOrNull { it.url == url }
        if (ch != null) playChannel(ch) else status.text = "Nothing to retry"
    }

    private fun resumeLast() {
        val url = prefs.getString("last_url", null) ?: run {
            status.text = "No previous channel"
            return
        }
        val ch = allChannels.firstOrNull { it.url == url }
            ?: defaultPool.firstOrNull { it.url == url }
        if (ch != null) playChannel(ch) else status.text = "Last channel not in current list"
    }

    private fun restoreLastTitle() {
        val name = prefs.getString("last_name", null) ?: return
        if (currentUrl == null) title.text = "Last watched: " + name + " (tap Resume)"
    }

    private fun toggleFavorite(channel: Channel) {
        val added = favorites.toggle(channel.url)
        if (favoritesOnly) {
            applyFilters()
        } else {
            channelAdapter.notifyDataSetChanged()
        }
        status.text = if (added) "Added to favorites" else "Removed from favorites"
    }

    private fun playRelative(delta: Int) {
        if (visibleChannels.isEmpty()) return
        val idx = visibleChannels.indexOfFirst { it.url == currentUrl }
        val next = if (idx < 0) 0 else (idx + delta + visibleChannels.size) % visibleChannels.size
        playChannel(visibleChannels[next])
    }

    private fun toggleFullscreen() {
        isFullscreen = !isFullscreen
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        if (isFullscreen) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            header.visibility = View.GONE
            title.visibility = View.GONE
            controlsScroll.visibility = View.GONE
            filtersRow.visibility = View.GONE
            search.visibility = View.GONE
            tabsScroll.visibility = View.GONE
            status.visibility = View.GONE
            recycler.visibility = View.GONE
            playerContainer.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
            requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
            header.visibility = View.VISIBLE
            title.visibility = View.VISIBLE
            controlsScroll.visibility = View.VISIBLE
            filtersRow.visibility = View.VISIBLE
            search.visibility = View.VISIBLE
            tabsScroll.visibility = View.VISIBLE
            status.visibility = View.VISIBLE
            recycler.visibility = View.VISIBLE
            playerContainer.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(220)
            ).apply {
                topMargin = dp(10)
                bottomMargin = dp(6)
            }
            requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        fullscreenBtn.text = if (isFullscreen) "⤢ Exit" else "⛶ Fullscreen"
        btnFs.text = if (isFullscreen) "⤢" else "⛶"
        playerContainer.requestLayout()
        showOverlay()
    }

    private fun enterPictureInPicture() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            Snackbar.make(root, "Picture-in-Picture needs Android 8.0 or newer", Snackbar.LENGTH_LONG).show()
            return
        }
        if (player?.isPlaying != true) {
            Snackbar.make(root, "Play a channel before opening PiP", Snackbar.LENGTH_SHORT).show()
            return
        }
        try {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            enterPictureInPictureMode(params)
        } catch (e: Exception) {
            Snackbar.make(root, "PiP is not available on this device", Snackbar.LENGTH_LONG).show()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: android.content.res.Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        if (!this::root.isInitialized) return
        if (isInPictureInPictureMode) {
            header.visibility = View.GONE
            title.visibility = View.GONE
            controlsScroll.visibility = View.GONE
            tabsScroll.visibility = View.GONE
            filtersRow.visibility = View.GONE
            search.visibility = View.GONE
            status.visibility = View.GONE
            recycler.visibility = View.GONE
            root.setPadding(0, 0, 0, 0)
            playerContainer.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
            overlay.visibility = View.GONE
        } else {
            root.setPadding(basePad[0], basePad[1], basePad[2], basePad[3])
            header.visibility = View.VISIBLE
            title.visibility = View.VISIBLE
            controlsScroll.visibility = View.VISIBLE
            tabsScroll.visibility = View.VISIBLE
            filtersRow.visibility = View.VISIBLE
            search.visibility = View.VISIBLE
            status.visibility = View.VISIBLE
            recycler.visibility = View.VISIBLE
            playerContainer.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(220)
            ).apply { topMargin = dp(10); bottomMargin = dp(6) }
            if (player?.isPlaying == true) showOverlay()
        }
    }

    override fun onStart() {
        super.onStart()
        uiHandler.post(progressRunnable)
    }

    override fun onStop() {
        super.onStop()
        uiHandler.removeCallbacks(progressRunnable)
        uiHandler.removeCallbacks(hideRunnable)
    }

    override fun onDestroy() {
        super.onDestroy()
        uiHandler.removeCallbacksAndMessages(null)
        scope.cancel()
        if (this::playerView.isInitialized) playerView.player = null
        player?.release()
        player = null
    }
}
