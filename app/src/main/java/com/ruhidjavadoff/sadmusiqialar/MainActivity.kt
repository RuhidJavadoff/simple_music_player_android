package com.ruhidjavadoff.sadmusiqialar

// Gərəkli bütün importlar
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import android.net.Uri
import android.graphics.drawable.Drawable
import androidx.core.graphics.drawable.DrawableCompat
import android.content.ActivityNotFoundException
import android.os.Bundle
// import android.graphics.Bitmap // BackgroundSetter-də istifadə olunur
// import android.graphics.drawable.BitmapDrawable // BackgroundSetter-də istifadə olunur
// import java.io.FileOutputStream // Artıq MainActivity-də lazım deyil
// import android.os.Environment // Artıq MainActivity-də lazım deyil
import com.ruhidjavadoff.sadmusiqialar.databinding.HeaderOnlineSectionBinding
import android.widget.Toast
import android.provider.MediaStore
import android.util.Log
import android.util.TypedValue
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.annotation.AttrRes
import androidx.annotation.ColorInt
import kotlinx.coroutines.flow.collectLatest
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.constraintlayout.widget.ConstraintSet
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.appbar.MaterialToolbar
import com.ruhidjavadoff.sadmusiqialar.data.Music
import com.ruhidjavadoff.sadmusiqialar.databinding.ActivityMainBinding
import com.ruhidjavadoff.sadmusiqialar.databinding.ActionModeToolbarCustomBinding
import com.ruhidjavadoff.sadmusiqialar.ui.activity.SettingsActivity
import com.ruhidjavadoff.sadmusiqialar.R
import com.ruhidjavadoff.sadmusiqialar.ui.fragment.SearchFilterFragment
import com.ruhidjavadoff.sadmusiqialar.ui.fragment.SortOptionsBottomSheetFragment
import com.ruhidjavadoff.sadmusiqialar.ui.fragment.SortOrder
import com.ruhidjavadoff.sadmusiqialar.ui.fragment.AlbumsFragment
import com.ruhidjavadoff.sadmusiqialar.ui.fragment.FullScreenPlayerFragment
import com.ruhidjavadoff.sadmusiqialar.ui.fragment.HomeFragment
import com.ruhidjavadoff.sadmusiqialar.ui.fragment.PodcastsFragment
import com.ruhidjavadoff.sadmusiqialar.ui.fragment.RadioFragment
import com.ruhidjavadoff.sadmusiqialar.utils.ActionModeController
import com.ruhidjavadoff.sadmusiqialar.utils.MiniPlayerManager
import com.ruhidjavadoff.sadmusiqialar.utils.PermissionUtils
import com.ruhidjavadoff.sadmusiqialar.utils.PlaybackManager
import com.ruhidjavadoff.sadmusiqialar.utils.PrefsHelper
import com.ruhidjavadoff.sadmusiqialar.viewmodel.MainViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import android.widget.TextView
import kotlin.random.Random
// import android.graphics.drawable.Drawable // BackgroundSetter-də istifadə olunur
// import com.bumptech.glide.Glide // BackgroundSetter-də istifadə olunur
// import com.bumptech.glide.request.target.CustomTarget // BackgroundSetter-də istifadə olunur
// import com.bumptech.glide.request.transition.Transition // BackgroundSetter-də istifadə olunur
// import java.io.File // BackgroundSetter-də istifadə olunur
// import jp.wasabeef.glide.transformations.BlurTransformation // BackgroundSetter-də istifadə olunur

// YENİ: BackgroundSetter üçün import
import com.ruhidjavadoff.sadmusiqialar.utils.BackgroundSetter


@androidx.media3.common.util.UnstableApi
class MainActivity : AppCompatActivity(),
    SearchFilterFragment.SearchFilterActionsListener,
    SortOptionsBottomSheetFragment.SortOptionListener,
    FragmentManager.OnBackStackChangedListener {

    private lateinit var binding: ActivityMainBinding
    private lateinit var actionModeBinding: ActionModeToolbarCustomBinding
    private lateinit var onlineHeaderBinding: HeaderOnlineSectionBinding

    private lateinit var requestPermissionLauncher: ActivityResultLauncher<String>
    private val TAG = "MainActivityLogs"
    private val viewModel: MainViewModel by viewModels()
    private lateinit var miniPlayerManager: MiniPlayerManager
    private lateinit var playbackManager: PlaybackManager
    private var searchFilterFragmentInstance: SearchFilterFragment? = null
    private var currentAppliedSortOrder: SortOrder = SortOrder.BY_A_TO_Z

    private lateinit var actionModeController: ActionModeController
    private lateinit var normalToolbar: MaterialToolbar

    private lateinit var toolbarQuoteTextView: TextView
    private var musicQuotes: Array<String>? = null
    private var quoteUpdateJob: Job? = null

    private enum class OnlineTab { PODCASTS, RADIO }
    private var currentOnlineTab: OnlineTab = OnlineTab.PODCASTS

    private val mainActivityOnBackPressedCallback = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
            val currentFragment = supportFragmentManager.findFragmentById(R.id.nav_host_fragment_container)
            if (currentFragment is HomeFragment && currentFragment.isSelectionModeActive()) {
                currentFragment.exitSelectionModeFromAdapter()
            } else {
                isEnabled = false // Disable this callback to avoid loop
                onBackPressedDispatcher.onBackPressed() // Delegate to default or other callbacks
                isEnabled = true // Re-enable for future back presses
            }
        }
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(PrefsHelper.updateAppLocale(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        PrefsHelper.applyInitialTheme(this)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        Log.d(TAG, "onCreate: Activity created.")

        // YENİ ÇAĞIRIŞ: Arxa fonu BackgroundSetter ilə tətbiq et
        BackgroundSetter.applyBackground(this, binding.root)

        currentAppliedSortOrder = SortOrder.valueOf(PrefsHelper.getSortOrderName(this))

        actionModeBinding = binding.actionModeHeader
        normalToolbar = binding.mainHeader.materialToolbar
        onlineHeaderBinding = binding.onlineHeader
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, windowInsets ->
            val systemBars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())

            // Yuxarıdakı header-lərinizə yuxarıdan boşluq (padding) veririk
            binding.mainHeader.root.setPadding(systemBars.left, systemBars.top, systemBars.right, 0)
            binding.onlineHeader.root.setPadding(systemBars.left, systemBars.top, systemBars.right, 0)

            // Aşağıdakı footer və naviqasiya menyusuna aşağıdan boşluq veririk
            binding.mainFooter.root.setPadding(systemBars.left, 0, systemBars.right, systemBars.bottom)
            binding.bottomNavigationView.setPadding(systemBars.left, 0, systemBars.right, systemBars.bottom)

            // İnsetlərin digər view-lərə də ötürülməsi üçün orijinal insetləri geri qaytarırıq
            WindowInsetsCompat.CONSUMED
        }
        try {
            toolbarQuoteTextView = binding.mainHeader.toolbarQuoteText
            musicQuotes = resources.getStringArray(R.array.music_quotes_or_facts)
            if (::toolbarQuoteTextView.isInitialized) {
                toolbarQuoteTextView.isSelected = true // For marquee effect
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error initializing toolbar_quote_text or loading quotes", e)
        }

        setSupportActionBar(normalToolbar)
        supportActionBar?.setDisplayShowTitleEnabled(false)

        actionModeController = ActionModeController(this, binding, actionModeBinding, viewModel, supportFragmentManager)
        playbackManager = PlaybackManager(this, this, viewModel)
        viewModel.playbackManager = this.playbackManager
        miniPlayerManager = MiniPlayerManager(binding.mainFooter)

        BackgroundSetter.applyBackground(this, binding.root)
        currentAppliedSortOrder = SortOrder.valueOf(PrefsHelper.getSortOrderName(this))

        setupPermissionLauncher()
        PermissionUtils.checkAndRequestAudioPermission(this, requestPermissionLauncher) {
            viewModel.loadMusic()
            viewModel.restoreLastPlaybackState(this)
        }

        observeViewModel()
        setupMiniPlayerControls()
        setupOnlineHeaderControls()

        try {
            searchFilterFragmentInstance =
                supportFragmentManager.findFragmentById(R.id.search_filter_fragment_container) as? SearchFilterFragment
        } catch (e: ClassCastException) {
            Log.e(TAG, "onCreate: SearchFilterFragment instance not found or of wrong type.", e)
        }

        if (savedInstanceState == null) {
            binding.bottomNavigationView.selectedItemId = R.id.navigation_home
            updateHeaderVisibility(isOnlineSection = false)
            replaceFragment(HomeFragment(), false)
        } else {
            val isCurrentlyOnline = binding.bottomNavigationView.selectedItemId == R.id.navigation_online
            updateHeaderVisibility(isOnlineSection = isCurrentlyOnline)
        }

        binding.bottomNavigationView.setOnItemSelectedListener { item ->
            supportFragmentManager.popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
            when (item.itemId) {
                R.id.navigation_home -> {
                    updateHeaderVisibility(isOnlineSection = false)
                    replaceFragment(HomeFragment(), false)
                    true
                }
                R.id.navigation_albums -> {
                    updateHeaderVisibility(isOnlineSection = false)
                    replaceFragment(AlbumsFragment(), false)
                    true
                }
                R.id.navigation_online -> {
                    updateHeaderVisibility(isOnlineSection = true)
                    currentOnlineTab = OnlineTab.PODCASTS
                    updateOnlineHeaderTabs()
                    replaceFragment(PodcastsFragment(), false)
                    true
                }
                else -> false
            }
        }
        supportFragmentManager.addOnBackStackChangedListener(this)
        onBackPressedDispatcher.addCallback(this, mainActivityOnBackPressedCallback)
        if (savedInstanceState == null && supportFragmentManager.backStackEntryCount == 0) {
            onBackStackChanged()
        }
        Log.i(TAG, "onCreate: Finished.")
    }

    override fun onStart() {
        super.onStart()
        Log.d(TAG, "onStart: Activity starting.")
        if (::playbackManager.isInitialized) {
            playbackManager.connectToSession()
        }

        if (binding.mainHeader.root.visibility == View.VISIBLE) {
            displayRandomQuote()
            startPeriodicQuoteUpdate()
        } else {
            stopPeriodicQuoteUpdate()
        }
        onBackStackChanged() // Ensure UI consistency when returning to activity
    }

    override fun onStop() {
        super.onStop()
        Log.d(TAG, "onStop: Activity stopping.")
        if (::playbackManager.isInitialized) {
            playbackManager.disconnectSession()
        }
        stopPeriodicQuoteUpdate()
        Log.d(TAG, "onStop: Activity stopped.")
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        val currentFragment = supportFragmentManager.findFragmentById(R.id.nav_host_fragment_container)
        val isFullScreenPlayerActive = currentFragment is FullScreenPlayerFragment

        if (binding.mainHeader.root.visibility == View.VISIBLE && !actionModeController.isActive && !isFullScreenPlayerActive) {
            Log.i(TAG, "onCreateOptionsMenu: Inflating normal menu (R.menu.header_menu).")
            menuInflater.inflate(R.menu.header_menu, menu)

            // --- YENİ KOD BAŞLAYIR ---
            // "Settings" ikonu üçün rəngi proqramlı şəkildə tətbiq et
            val settingsItem = menu.findItem(R.id.action_settings)
            settingsItem?.icon?.let { icon ->
                val typedValue = TypedValue()
                theme.resolveAttribute(com.google.android.material.R.attr.colorPrimary, typedValue, true)
                val colorPrimary = typedValue.data

                val wrappedIcon: Drawable = DrawableCompat.wrap(icon)
                DrawableCompat.setTint(wrappedIcon, colorPrimary)
                // wrappedIcon.mutate() əlavə etmək də yaxşı praktikadır,
                // əgər bu drawable başqa yerdə də istifadə olunursa,
                // rəng dəyişikliyinin yalnız bu menyuya təsir etməsini təmin edir.
                // Bu halda lazım olmaya bilər, amma zərəri yoxdur.
                settingsItem.icon = wrappedIcon.mutate()
            }
            // --- YENİ KOD BİTİR ---

            return true
        }
        Log.d(TAG, "onCreateOptionsMenu: Normal menu not inflated. isMainHeaderVisible=${binding.mainHeader.root.visibility == View.VISIBLE}, isActionModeActive=${actionModeController.isActive}, isFullScreenPlayerActive=$isFullScreenPlayerActive")
        menu.clear()
        return false
    }


    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        Log.d(TAG, "onOptionsItemSelected: Item '${item.title}' (ID: ${item.itemId}) selected.")
        if (binding.mainHeader.root.visibility == View.VISIBLE && !actionModeController.isActive) {
            val currentFragment = supportFragmentManager.findFragmentById(R.id.nav_host_fragment_container)
            if (currentFragment !is FullScreenPlayerFragment) {
                return when (item.itemId) {
                    R.id.action_donate -> {
                        Log.d(TAG, "Donate menu item selected.")
                        openUrl("https://ruhidjavadoff.site/donate")
                        true
                    }
                    R.id.action_settings -> {
                        Log.d(TAG, "Settings menu item selected.")
                        openSettingsScreen()
                        true
                    }
                    else -> super.onOptionsItemSelected(item)
                }
            }
        }
        return super.onOptionsItemSelected(item)
    }

    private fun setupPermissionLauncher() {
        requestPermissionLauncher =
            registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted: Boolean ->
                if (isGranted) {
                    Log.i(TAG, "PermissionResultLauncher: Permission GRANTED. Loading initial data...")
                    viewModel.loadMusic()
                    viewModel.restoreLastPlaybackState(this)
                } else {
                    Log.w(TAG, "PermissionResultLauncher: Storage permission DENIED by user.")
                    Toast.makeText(this, R.string.permission_denied_message, Toast.LENGTH_LONG).show()
                }
            }
    }
// Hissə 1-in sonu (setupMiniPlayerControls metodundan əvvəl)
private fun setupMiniPlayerControls() {
    if (!::playbackManager.isInitialized) {
        Log.e(TAG, "setupMiniPlayerControls: PlaybackManager not initialized!")
        return
    }
    binding.mainFooter.btnMiniPlayerPlayPause.setOnClickListener {
        if (playbackManager.isPlaying.value) playbackManager.pause() else playbackManager.play()
    }
    binding.mainFooter.btnMiniPlayerNext.setOnClickListener { playbackManager.seekToNext() }
    binding.mainFooter.btnMiniPlayerPrevious.setOnClickListener { playbackManager.seekToPrevious() }
    binding.mainFooter.root.setOnClickListener { openFullScreenPlayer() }
}

    private fun setupOnlineHeaderControls() {
        onlineHeaderBinding.tabPodcasts.setOnClickListener {
            if (currentOnlineTab != OnlineTab.PODCASTS) {
                currentOnlineTab = OnlineTab.PODCASTS
                updateOnlineHeaderTabs()
                replaceFragment(PodcastsFragment(), false)
                Log.d(TAG, "Podcast tab selected, PodcastsFragment loaded.")
            }
        }
        onlineHeaderBinding.tabRadio.setOnClickListener {
            if (currentOnlineTab != OnlineTab.RADIO) {
                currentOnlineTab = OnlineTab.RADIO
                updateOnlineHeaderTabs()
                replaceFragment(RadioFragment(), false)
                Log.d(TAG, "Radio tab selected, RadioFragment loaded.")
            }
        }
        onlineHeaderBinding.btnOnlineSectionSettings.setOnClickListener {
            Log.d(TAG, "Online section settings button clicked.")
            openSettingsScreen()
        }
    }

    @ColorInt
    private fun Context.getColorFromAttr(@AttrRes attrRes: Int): Int {
        val typedValue = TypedValue()
        theme.resolveAttribute(attrRes, typedValue, true)
        return typedValue.data
    }

    private fun updateOnlineHeaderTabs() {
        val selectedColor = getColorFromAttr(com.google.android.material.R.attr.colorPrimary)
        val unselectedColor = getColorFromAttr(com.google.android.material.R.attr.colorOnSurfaceVariant)
        val selectedTint = ColorStateList.valueOf(selectedColor)
        val unselectedTint = ColorStateList.valueOf(unselectedColor)

        onlineHeaderBinding.iconPodcasts.imageTintList = if (currentOnlineTab == OnlineTab.PODCASTS) selectedTint else unselectedTint
        onlineHeaderBinding.textPodcasts.setTextColor(if (currentOnlineTab == OnlineTab.PODCASTS) selectedColor else unselectedColor)

        onlineHeaderBinding.iconRadio.imageTintList = if (currentOnlineTab == OnlineTab.RADIO) selectedTint else unselectedTint
        onlineHeaderBinding.textRadio.setTextColor(if (currentOnlineTab == OnlineTab.RADIO) selectedColor else unselectedColor)
        Log.d(TAG, "Online header tabs updated. Current active: $currentOnlineTab")
    }

    private fun updateHeaderVisibility(isOnlineSection: Boolean) {
        Log.d(TAG, "--> updateHeaderVisibility CALLED with isOnlineSection = $isOnlineSection")
        val constraintLayout = binding.root
        val constraintSet = ConstraintSet()
        constraintSet.clone(constraintLayout)

        if (isOnlineSection) {
            Log.d(TAG, "updateHeaderVisibility: Configuring for ONLINE section.")
            constraintSet.setVisibility(binding.mainHeader.root.id, ConstraintSet.GONE)
            constraintSet.setVisibility(binding.onlineHeader.root.id, ConstraintSet.VISIBLE)
            constraintSet.setVisibility(binding.searchFilterFragmentContainer.id, ConstraintSet.GONE)

            if (supportActionBar != null && normalToolbar == supportActionBar?.customView?.parent) {
                setSupportActionBar(null)
            }
            stopPeriodicQuoteUpdate()
            if (::toolbarQuoteTextView.isInitialized) toolbarQuoteTextView.visibility = View.GONE

            constraintSet.clear(R.id.nav_host_fragment_container, ConstraintSet.TOP)
            constraintSet.connect(R.id.nav_host_fragment_container, ConstraintSet.TOP, binding.onlineHeader.root.id, ConstraintSet.BOTTOM)
        } else {
            Log.d(TAG, "updateHeaderVisibility: Configuring for MAIN section.")
            constraintSet.setVisibility(binding.mainHeader.root.id, ConstraintSet.VISIBLE)
            constraintSet.setVisibility(binding.onlineHeader.root.id, ConstraintSet.GONE)
            constraintSet.setVisibility(binding.searchFilterFragmentContainer.id, ConstraintSet.VISIBLE)

            if (::normalToolbar.isInitialized && (supportActionBar == null || normalToolbar != supportActionBar?.customView?.parent)) {
                setSupportActionBar(normalToolbar)
                supportActionBar?.setDisplayShowTitleEnabled(false)
            }

            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                displayRandomQuote()
                startPeriodicQuoteUpdate()
            }

            constraintSet.clear(R.id.nav_host_fragment_container, ConstraintSet.TOP)
            constraintSet.connect(R.id.nav_host_fragment_container, ConstraintSet.TOP, binding.searchFilterFragmentContainer.id, ConstraintSet.BOTTOM)
        }
        constraintSet.applyTo(constraintLayout)
        Log.d(TAG, "updateHeaderVisibility: ConstraintSet APPLIED.")

        binding.mainFooter.root.visibility =
            if (isOnlineSection || viewModel.miniPlayerTrack.value == null) {
                View.GONE
            } else {
                View.VISIBLE
            }

        constraintLayout.post {
            Log.d(TAG, "updateHeaderVisibility (POST-LAYOUT): main_header vis=${visibilityToString(binding.mainHeader.root.visibility)}")
            Log.d(TAG, "updateHeaderVisibility (POST-LAYOUT): online_header vis=${visibilityToString(binding.onlineHeader.root.visibility)}")
            Log.d(TAG, "updateHeaderVisibility (POST-LAYOUT): search_filter_container vis=${visibilityToString(binding.searchFilterFragmentContainer.visibility)}")
            if (::toolbarQuoteTextView.isInitialized) {
                toolbarQuoteTextView.visibility = if (binding.mainHeader.root.visibility == View.VISIBLE && musicQuotes?.isNotEmpty() == true) {
                    View.VISIBLE
                } else {
                    View.GONE
                }
            }
        }
        invalidateOptionsMenu()
    }

    private fun visibilityToString(visibility: Int): String {
        return when (visibility) {
            View.VISIBLE -> "VISIBLE (0)"
            View.INVISIBLE -> "INVISIBLE (4)"
            View.GONE -> "GONE (8)"
            else -> "UNKNOWN ($visibility)"
        }
    }

    private fun observeViewModel() {
        Log.d(TAG, "observeViewModel (Activity Level) called.")
        lifecycleScope.launch {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                Log.d(TAG, "observeViewModel: Lifecycle is STARTED, launching main collectors.")

                launch {
                    viewModel.miniPlayerTrack.collectLatest { track ->
                        val currentFragment = supportFragmentManager.findFragmentById(R.id.nav_host_fragment_container)
                        val isFullScreenPlayerActive = currentFragment is FullScreenPlayerFragment

                        val isOnlineSectionActive = binding.bottomNavigationView.selectedItemId == R.id.navigation_online

                        val shouldShowOfflineMiniPlayer = !isFullScreenPlayerActive && !isOnlineSectionActive && track != null
                        binding.mainFooter.root.visibility = if (shouldShowOfflineMiniPlayer) View.VISIBLE else View.GONE

                        Log.d(TAG, "observeViewModel(track): Footer visibility updated. Show: $shouldShowOfflineMiniPlayer (isFullScreen=$isFullScreenPlayerActive, isOnline=$isOnlineSectionActive, trackNotNull=${track != null})")

                        if (::miniPlayerManager.isInitialized) {
                            miniPlayerManager.updateTrackInfo(track)
                        }
                    }
                }

                if (::playbackManager.isInitialized) {
                    launch {
                        playbackManager.isPlaying.collectLatest { isPlaying ->
                            if (::miniPlayerManager.isInitialized) {
                                miniPlayerManager.updatePlaybackState(isPlaying)
                            }
                        }
                    }
                    launch {
                        playbackManager.currentMediaId.collectLatest { mediaIdFromPlaybackManager ->
                            val currentMiniPlayerTrackMediaId = viewModel.miniPlayerTrack.value?.let {
                                try {
                                    ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, it.id).toString()
                                } catch (e: Exception) {
                                    Log.e(TAG, "Error creating content URI for track ID ${it.id}", e)
                                    null
                                }
                            }

                            if (mediaIdFromPlaybackManager != null && mediaIdFromPlaybackManager != currentMiniPlayerTrackMediaId) {
                                Log.i(TAG, "MainActivity Observer: PlaybackManager media ID ('$mediaIdFromPlaybackManager') differs from ViewModel miniPlayerTrack ID ('$currentMiniPlayerTrackMediaId'). Updating ViewModel.")
                                viewModel.findTrackByMediaId(mediaIdFromPlaybackManager)?.let { foundTrack ->
                                    viewModel.onTrackSelected(foundTrack)
                                } ?: Log.w(TAG, "MainActivity Observer: Track not found for media ID: $mediaIdFromPlaybackManager")
                            } else if (mediaIdFromPlaybackManager == null && currentMiniPlayerTrackMediaId != null) {
                                Log.i(TAG, "MainActivity Observer: PlaybackManager media ID is null, clearing ViewModel miniPlayerTrack.")
                                viewModel.onTrackSelected(null)
                            }
                        }
                    }
                } else {
                    Log.w(TAG, "observeViewModel: PlaybackManager not initialized, skipping its collectors.")
                }
            }
        }
    }

    private fun displayRandomQuote() {
        if (!::toolbarQuoteTextView.isInitialized) return
        musicQuotes?.takeIf { it.isNotEmpty() }?.let { quotes ->
            val randomIndex = Random.nextInt(quotes.size)
            toolbarQuoteTextView.text = quotes[randomIndex]
            toolbarQuoteTextView.visibility = if (binding.mainHeader.root.visibility == View.VISIBLE) View.VISIBLE else View.GONE
        } ?: run {
            toolbarQuoteTextView.text = ""
            toolbarQuoteTextView.visibility = View.GONE
        }
    }

    private fun startPeriodicQuoteUpdate() {
        if (quoteUpdateJob?.isActive == true) return
        quoteUpdateJob?.cancel()
        quoteUpdateJob = lifecycleScope.launch {
            while (true) {
                delay(10000L)
                if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) && binding.mainHeader.root.visibility == View.VISIBLE) {
                    displayRandomQuote()
                }
            }
        }
        Log.d(TAG, "Started periodic quote update.")
    }

    private fun stopPeriodicQuoteUpdate() {
        if (quoteUpdateJob?.isActive == true) {
            quoteUpdateJob?.cancel()
            quoteUpdateJob = null
            Log.d(TAG, "Stopped periodic quote update.")
        }
    }

    private fun replaceFragment(fragment: Fragment, addToBackStack: Boolean) {
        val fragmentName = fragment.javaClass.simpleName
        Log.d(TAG, "Replacing fragment with $fragmentName, addToBackStack: $addToBackStack")
        val currentFragment = supportFragmentManager.findFragmentById(R.id.nav_host_fragment_container)
        if (currentFragment?.javaClass == fragment.javaClass && !addToBackStack) {
            Log.d(TAG, "Fragment $fragmentName is already displayed. No transaction needed if not adding to backstack.")
            return
        }

        try {
            val transaction = supportFragmentManager.beginTransaction()
            transaction.replace(R.id.nav_host_fragment_container, fragment, fragmentName)
            if (addToBackStack) {
                transaction.addToBackStack(fragmentName)
            }
            transaction.commit()
            Log.d(TAG, "Fragment transaction for $fragmentName committed.")
        } catch (e: IllegalStateException) {
            Log.e(TAG, ">>> MA: replaceFragment: Error committing fragment transaction for $fragmentName. State loss?", e)
        } catch (e: Exception) {
            Log.e(TAG, ">>> MA: replaceFragment: Generic error during fragment transaction for $fragmentName.", e)
        }
    }

    private fun openUrl(url: String?) {
        if (url.isNullOrEmpty()) {
            Toast.makeText(this, R.string.error_url_not_found, Toast.LENGTH_SHORT).show()
            return
        }
        Log.d(TAG, "openUrl: Attempting to open URL: $url")
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.error_no_app_to_open_link, Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Log.e(TAG, "Error opening URL: $url", e)
            Toast.makeText(this, R.string.error_opening_link, Toast.LENGTH_SHORT).show()
        }
    }

    private fun openSettingsScreen() {
        Log.d(TAG, "openSettingsScreen: Navigating to SettingsActivity.")
        startActivity(Intent(this, SettingsActivity::class.java))
    }

    override fun onSearchQueryChanged(query: String) {
        viewModel.setSearchQuery(query)
    }

    override fun onSortFilterClicked() {
        if (supportFragmentManager.findFragmentByTag(SortOptionsBottomSheetFragment.TAG) == null) {
            val sheet = SortOptionsBottomSheetFragment.newInstance(currentAppliedSortOrder)
            sheet.show(supportFragmentManager, SortOptionsBottomSheetFragment.TAG)
        } else {
            Log.d(TAG, "SortOptionsBottomSheetFragment is already showing.")
        }
    }

    override fun onSortOptionSelected(sortOrder: SortOrder) {
        currentAppliedSortOrder = sortOrder
        viewModel.setSortOrder(sortOrder)
        PrefsHelper.saveSortOrderName(this, sortOrder.name)
    }

    fun showActionMode(selectedCount: Int) {
        if (::actionModeController.isInitialized && !actionModeController.isActive) {
            actionModeController.startActionMode(selectedCount)
            if(supportActionBar != null && normalToolbar == supportActionBar?.customView?.parent) {
                setSupportActionBar(null)
            }
            invalidateOptionsMenu()
        } else if (::actionModeController.isInitialized && actionModeController.isActive) {
            actionModeController.updateTitle(selectedCount)
        }
    }

    fun hideActionMode() {
        if (::actionModeController.isInitialized && actionModeController.isActive) {
            actionModeController.finishActionMode()
            val isOnlineSectionActive = binding.bottomNavigationView.selectedItemId == R.id.navigation_online
            val currentFragment = supportFragmentManager.findFragmentById(R.id.nav_host_fragment_container)
            if (!isOnlineSectionActive && currentFragment !is FullScreenPlayerFragment && ::normalToolbar.isInitialized) {
                setSupportActionBar(normalToolbar)
                supportActionBar?.setDisplayShowTitleEnabled(false)
            }
            invalidateOptionsMenu()
        }
    }

    fun updateActionModeTitle(selectedCount: Int) {
        if (::actionModeController.isInitialized && actionModeController.isActive) {
            actionModeController.updateTitle(selectedCount)
        }
    }

    fun openFullScreenPlayer() {
        val currentFragment = supportFragmentManager.findFragmentById(R.id.nav_host_fragment_container)
        if (currentFragment is FullScreenPlayerFragment) {
            Log.d(TAG, "FullScreenPlayer is already open.")
            return
        }
        Log.d(TAG, "Opening FullScreenPlayerFragment.")
        replaceFragment(FullScreenPlayerFragment(), true)
    }

    fun openFullScreenPlayerAndPlay(track: Music, listToPlay: List<Music>) {
        Log.d(TAG, "Opening FullScreenPlayerFragment and playing track: ${track.title}")
        viewModel.playSpecificTrackFromList(track, listToPlay)
        openFullScreenPlayer()
    }

    override fun onBackStackChanged() {
        val currentFragment = supportFragmentManager.findFragmentById(R.id.nav_host_fragment_container)
        val backStackCount = supportFragmentManager.backStackEntryCount
        Log.i(TAG, "--> onBackStackChanged: Current fragment is ${currentFragment?.javaClass?.simpleName ?: "None"}. Backstack count: $backStackCount")
        val isFullScreenPlayerActive = currentFragment is FullScreenPlayerFragment
        if (actionModeController.isActive && !isFullScreenPlayerActive) {
            Log.d(TAG, "onBackStackChanged: Hiding action mode as FullScreenPlayer is not active.")
            hideActionMode()
        }
        if (isFullScreenPlayerActive) {
            Log.d(TAG, "onBackStackChanged: FullScreenPlayer is active. Hiding main layout elements.")
            hideMainLayoutElementsForFullScreen()
        } else {
            Log.d(TAG, "onBackStackChanged: FullScreenPlayer is NOT active. Showing main layout elements.")
            showMainLayoutElements()
            val isOnlineSectionCurrentlySelectedInBottomNav = binding.bottomNavigationView.selectedItemId == R.id.navigation_online
            Log.d(TAG, "onBackStackChanged: Checking header visibility. isOnlineSectionCurrentlySelected = $isOnlineSectionCurrentlySelectedInBottomNav")
            updateHeaderVisibility(isOnlineSectionCurrentlySelectedInBottomNav)
        }
        invalidateOptionsMenu()
        Log.i(TAG, "<-- onBackStackChanged: Processing finished.")
    }

    private fun hideMainLayoutElementsForFullScreen() {
        Log.d(TAG, "--> hideMainLayoutElementsForFullScreen: Hiding main layout elements.")
        binding.mainHeader.root.visibility = View.GONE
        binding.onlineHeader.root.visibility = View.GONE
        binding.searchFilterFragmentContainer.visibility = View.GONE
        binding.mainFooter.root.visibility = View.GONE
        binding.bottomNavigationView.visibility = View.GONE
        val constraintLayout = binding.root
        val constraintSet = ConstraintSet()
        constraintSet.clone(constraintLayout)
        constraintSet.connect(R.id.nav_host_fragment_container, ConstraintSet.TOP, ConstraintSet.PARENT_ID, ConstraintSet.TOP)
        constraintSet.connect(R.id.nav_host_fragment_container, ConstraintSet.BOTTOM, ConstraintSet.PARENT_ID, ConstraintSet.BOTTOM)
        constraintSet.connect(R.id.nav_host_fragment_container, ConstraintSet.START, ConstraintSet.PARENT_ID, ConstraintSet.START)
        constraintSet.connect(R.id.nav_host_fragment_container, ConstraintSet.END, ConstraintSet.PARENT_ID, ConstraintSet.END)
        constraintSet.applyTo(constraintLayout)
        Log.d(TAG, "<-- hideMainLayoutElementsForFullScreen: Finished.")
    }

    private fun showMainLayoutElements() {
        Log.d(TAG, "--> showMainLayoutElements: Showing main layout elements.")
        binding.bottomNavigationView.visibility = View.VISIBLE
        val isOnlineSectionActive = binding.bottomNavigationView.selectedItemId == R.id.navigation_online
        val shouldShowOfflineMiniPlayer = !isOnlineSectionActive && viewModel.miniPlayerTrack.value != null
        binding.mainFooter.root.visibility = if (shouldShowOfflineMiniPlayer) View.VISIBLE else View.GONE
        Log.d(TAG, "showMainLayoutElements: Footer visibility updated. Show: $shouldShowOfflineMiniPlayer (isOnline=$isOnlineSectionActive, trackNotNull=${viewModel.miniPlayerTrack.value != null})")
        val constraintLayout = binding.root
        val constraintSet = ConstraintSet()
        constraintSet.clone(constraintLayout)
        constraintSet.clear(R.id.nav_host_fragment_container, ConstraintSet.TOP)
        constraintSet.connect(R.id.nav_host_fragment_container, ConstraintSet.BOTTOM, R.id.main_footer, ConstraintSet.TOP)
        constraintSet.connect(R.id.nav_host_fragment_container, ConstraintSet.START, ConstraintSet.PARENT_ID, ConstraintSet.START)
        constraintSet.connect(R.id.nav_host_fragment_container, ConstraintSet.END, ConstraintSet.PARENT_ID, ConstraintSet.END)
        constraintSet.applyTo(constraintLayout)
        Log.d(TAG, "<-- showMainLayoutElements: Finished.")
    }

    @Deprecated("Use OnBackPressedDispatcher instead", ReplaceWith("onBackPressedDispatcher.onBackPressed()"))
    override fun onBackPressed() {
        super.onBackPressed()
    }

    override fun onSupportNavigateUp(): Boolean {
        if (actionModeController.isActive) {
            hideActionMode()
            return true
        }
        if (supportFragmentManager.popBackStackImmediate()) {
            return true
        }
        return super.onSupportNavigateUp()
    }

    override fun onDestroy() {
        super.onDestroy()
        supportFragmentManager.removeOnBackStackChangedListener(this)
        Log.i(TAG, "onDestroy: Activity destroyed.")
    }
} // MainActivity sinfinin sonu
