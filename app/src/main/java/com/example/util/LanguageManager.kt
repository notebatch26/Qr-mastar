package com.example.util

import android.content.Context
import androidx.compose.runtime.compositionLocalOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppLanguage(val code: String, val displayName: String) {
    ENGLISH("en", "English"),
    HINDI("hi", "हिन्दी (Hindi)")
}

object LanguageManager {
    private const val PREFS_NAME = "qr_hub_settings"
    private const val KEY_LANGUAGE = "app_language"

    private val _currentLanguage = MutableStateFlow(AppLanguage.ENGLISH)
    val currentLanguage: StateFlow<AppLanguage> = _currentLanguage.asStateFlow()

    fun init(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedCode = prefs.getString(KEY_LANGUAGE, AppLanguage.ENGLISH.code)
        _currentLanguage.value = if (savedCode == AppLanguage.HINDI.code) {
            AppLanguage.HINDI
        } else {
            AppLanguage.ENGLISH
        }
    }

    fun setLanguage(context: Context, language: AppLanguage) {
        _currentLanguage.value = language
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANGUAGE, language.code)
            .apply()
    }
}

data class NavStrings(
    val tabScan: String,
    val tabGenerate: String,
    val tabHistory: String,
    val tabAiStudio: String,
    val tabPlayHub: String,
    val titleScan: String,
    val titleGenerate: String,
    val titleHistory: String,
    val titleAiStudio: String,
    val titlePlayHub: String,
    val titleMap: String,
    val openMapDesc: String
)

data class AuthSettingsStrings(
    val authSubtitle: String,
    val authFeatureCloudTitle: String,
    val authFeatureCloudSub: String,
    val authFeatureAiTitle: String,
    val authFeatureAiSub: String,
    val authFeaturePlayTitle: String,
    val authFeaturePlaySub: String,
    val signInWithGoogle: String,
    val connecting: String,
    val skipSignIn: String,
    val limitedModeNote: String,
    val signOut: String,
    val guestBadge: String,
    val signedInBadge: String,
    val settingsTitle: String,
    val languageSectionTitle: String,
    val languageSectionSubtitle: String,
    val themeSectionTitle: String,
    val themeSectionSubtitle: String,
    val themeSystem: String,
    val themeLight: String,
    val themeDark: String,
    val cycleThemeDesc: String,
    val hapticSectionTitle: String,
    val hapticSectionSubtitle: String,
    val accountSectionTitle: String,
    val close: String,
    val unlockAiTitle: String,
    val unlockAiDesc: String,
    val unlockPlayTitle: String,
    val unlockPlayDesc: String,
    val unlockCloudHistoryTitle: String,
    val unlockCloudHistoryDesc: String,
    val signInRequiredTag: String
)

data class ScanStrings(
    val scanHeader: String,
    val toggleFlashDesc: String,
    val galleryPickDesc: String,
    val cameraPermTitle: String,
    val cameraPermDesc: String,
    val grantPermission: String,
    val galleryDecodeTitle: String,
    val ok: String,
    val copy: String,
    val copyToClipboard: String,
    val copiedToClipboard: String,
    val copiedToast: String,
    val share: String,
    val shareQrTitle: String,
    val actionAddWifi: String,
    val actionSaveContact: String,
    val actionOpenSite: String,
    val actionCall: String,
    val actionSendSms: String,
    val actionSendEmail: String,
    val actionWebSearch: String,
    val actionOpenMap: String,
    val scanModeSingle: String,
    val scanModeBatch: String,
    val batchQueueTitle: String,
    val batchCapturedSuffix: String,
    val batchHintScanMore: String,
    val batchAlreadyScanned: String,
    val batchAddedPrefix: String,
    val batchCollectionNameLabel: String,
    val batchDefaultTitlePrefix: String,
    val saveCollectionBtn: String,
    val clearBatchBtn: String,
    val batchSavedToast: String,
    val badgeBatch: String,
    val batchItemsSuffix: String,
    val copyAllBtn: String,
    val shareAllBtn: String
)

data class GenerateStrings(
    val selectQrType: String,
    val typeText: String,
    val typeUrl: String,
    val typeWifi: String,
    val typeContact: String,
    val typePhone: String,
    val typeEmail: String,
    val typeSms: String,
    val typeLocation: String,
    val latitudeLabel: String,
    val longitudeLabel: String,
    val locationNameLabel: String,
    val useCurrentGpsBtn: String,
    val pickOnMapBtn: String,
    val enterDetails: String,
    val enterTextLabel: String,
    val enterTextHint: String,
    val websiteUrlLabel: String,
    val wifiSsidLabel: String,
    val passwordLabel: String,
    val securityTypeLabel: String,
    val openNoPass: String,
    val fullNameLabel: String,
    val phoneNumberLabel: String,
    val emailLabel: String,
    val orgLabel: String,
    val emailAddressLabel: String,
    val subjectLabel: String,
    val bodyLabel: String,
    val smsPhoneLabel: String,
    val smsMessageLabel: String,
    val styleOptionsTitle: String,
    val fgColorLabel: String,
    val bgColorLabel: String,
    val eyeShapeLabel: String,
    val square: String,
    val rounded: String,
    val circle: String,
    val leaf: String,
    val dotStyleLabel: String,
    val squarePixels: String,
    val roundedDots: String,
    val circleDots: String,
    val diamondDots: String,
    val customColorBtn: String,
    val customColorTitle: String,
    val hexColorLabel: String,
    val applyColorBtn: String,
    val swapColorsBtn: String,
    val resetStyleBtn: String,
    val lowContrastWarning: String,
    val centerLogoLabel: String,
    val none: String,
    val qrLogoCardTitle: String,
    val uploadLogoBtn: String,
    val changeLogoBtn: String,
    val removeLogoDesc: String,
    val customLogoLabel: String,
    val logoShapeLabel: String,
    val logoSizeLabel: String,
    val logoScannableHint: String,
    val logoLoadErrorToast: String,
    val createModeQr: String,
    val createModeBulkCsv: String,
    val createModeBarcode: String,
    val selectBarcodeFormat: String,
    val barcodeValueLabel: String,
    val showBarcodeTextLabel: String,
    val fillSampleBtn: String,
    val barcodeReadyTitle: String,
    val enterBarcodePrompt: String,
    val actionLookupProduct: String,
    val typeBarcode: String,
    val alignCodeHint: String,
    val qrReadyTitle: String,
    val saveToHistoryBtn: String,
    val savedToHistoryToast: String,
    val saveToGalleryBtn: String,
    val savedToGalleryToast: String,
    val saveErrorToast: String,
    val shareBtn: String,
    val enterDetailsPrompt: String,
    val bulkCsvHeaderTitle: String,
    val bulkCsvSubtitle: String,
    val bulkUploadCsvBtn: String,
    val bulkLoadSampleBtn: String,
    val bulkPasteCsvLabel: String,
    val bulkPasteCsvHint: String,
    val bulkHasHeaderLabel: String,
    val bulkContentColLabel: String,
    val bulkLabelColLabel: String,
    val bulkNoLabelCol: String,
    val bulkRowsDetectedPrefix: String,
    val bulkRowsDetectedSuffix: String,
    val bulkCollectionTitleLabel: String,
    val bulkGenerateAllBtn: String,
    val bulkGeneratingProgress: String,
    val bulkGeneratedCountSuffix: String,
    val bulkSaveAllGalleryBtn: String,
    val bulkSaveAllHistoryBtn: String,
    val bulkShareZipBtn: String,
    val bulkClearBtn: String,
    val bulkSavedGalleryPrefix: String,
    val bulkSavedHistoryToast: String,
    val bulkEmptyCsvToast: String,
    val bulkCsvLoadErrorToast: String,
    val bulkFileLoadedToast: String,
    val bulkDownloadOneDesc: String,
    val bulkShareOneDesc: String,
    val bulkTapToPreviewHint: String
)

data class HistoryStrings(
    val cloudSyncTab: String,
    val localStorageTab: String,
    val searchHistoryHint: String,
    val filterAll: String,
    val filterScanned: String,
    val filterGenerated: String,
    val filterPanelLabel: String,
    val codeTypeFilterLabel: String,
    val dateFilterLabel: String,
    val allTypes: String,
    val dateAny: String,
    val dateToday: String,
    val dateLast7Days: String,
    val dateLast30Days: String,
    val datePickCustom: String,
    val resetFiltersBtn: String,
    val clearLocalTitle: String,
    val clearLocalDesc: String,
    val yesClear: String,
    val cancel: String,
    val localClearedToast: String,
    val noHistoryFound: String,
    val noMatchingResults: String,
    val emptyHistoryHint: String,
    val tryAnotherQuery: String,
    val badgeGenerated: String,
    val badgeScanned: String,
    val typePrefix: String,
    val datePrefix: String,
    val deleteDesc: String,
    val syncStatusActive: String,
    val syncNowBtn: String,
    val syncingText: String,
    val allSyncedText: String,
    val localPendingSuffix: String,
    val syncedAcrossDevicesSuffix: String,
    val syncedSuccessToast: String,
    val clearCloudTitle: String,
    val clearCloudDesc: String,
    val cloudClearedToast: String,
    val saveToLocalDesc: String,
    val savedLocallyToast: String,
    val syncedBadgeDesc: String,
    val pendingSyncBadgeDesc: String
)

data class AiStudioStrings(
    val aiSubChat: String,
    val aiSubImage: String,
    val aiSubVoice: String,
    val aiSubSaved: String,
    val clearChatDesc: String,
    val chatPlaceholderNormal: String,
    val chatPlaceholderSearch: String,
    val chatPlaceholderMaps: String,
    val thinking: String,
    val sourcesLabel: String,
    val makeQrBtn: String,
    val saveCloudBtn: String,
    val savedCloudToast: String,
    val savedNotesEmpty: String,
    val imageStudioTitle: String,
    val imageStudioSubtitle: String,
    val editModeActive: String,
    val editModeSubtitle: String,
    val imagePromptLabel: String,
    val imageEditPromptLabel: String,
    val imagePromptHint: String,
    val pickPhotoBtn: String,
    val generateImageBtn: String,
    val editImageBtn: String,
    val generatedImagePlaceholder: String,
    val generatingImageProgress: String,
    val editThisImageBtn: String,
    val saveGalleryBtn: String,
    val liveVoiceTitle: String,
    val liveVoiceSubtitle: String,
    val tapToStartVoice: String,
    val connectingLive: String,
    val liveActiveSpeak: String,
    val audioTranscribeTitle: String,
    val audioTranscribeSubtitle: String,
    val recordAudioBtn: String,
    val stopAndTranscribeBtn: String,
    val transcribingBtn: String,
    val recordingActiveHint: String,
    val transcribingProgress: String,
    val makeTranscriptQrBtn: String
)

data class PlayHubStrings(
    val playSubGame: String,
    val playSub3D: String,
    val playSubMaps: String,
    val scoreLabel: String,
    val levelLabel: String,
    val bestLabel: String,
    val gamePaused: String,
    val gameOver: String,
    val gameTitleDesc: String,
    val gameOverSaved: String,
    val startGameBtn: String,
    val resumeGameBtn: String,
    val playAgainBtn: String,
    val cloudTopScores: String,
    val noScoresYet: String,
    val loading: String,
    val scene3dTitle: String,
    val scene3dSubtitle: String,
    val spinChip: String,
    val wireChip: String,
    val zoomLabel: String,
    val mapsFinderTitle: String,
    val fetchingLocation: String,
    val grantLocPrompt: String,
    val allowBtn: String,
    val mapsSearchHint: String,
    val mapsIdleHint: String,
    val mapTapToPinHint: String,
    val mapDroppedPin: String,
    val mapDirectionsBtn: String,
    val mapCreateQrBtn: String,
    val mapLayerStreets: String,
    val mapLayerClassic: String,
    val mapLayerDark: String,
    val mapNoSearchResults: String,
    val mapSearchFailed: String,
    val mapCurrentLocation: String
)

/**
 * Modularized string table keeping every constructor well under Dalvik/ART's 255-register
 * invoke-direct/range limit while exposing every string property directly on AppStrings.
 */
data class AppStrings(
    val isHindi: Boolean,
    val nav: NavStrings,
    val auth: AuthSettingsStrings,
    val scan: ScanStrings,
    val generate: GenerateStrings,
    val history: HistoryStrings,
    val ai: AiStudioStrings,
    val play: PlayHubStrings
) {
    // Navigation & TopBar
    val tabScan: String get() = nav.tabScan
    val tabGenerate: String get() = nav.tabGenerate
    val tabHistory: String get() = nav.tabHistory
    val tabAiStudio: String get() = nav.tabAiStudio
    val tabPlayHub: String get() = nav.tabPlayHub
    val titleScan: String get() = nav.titleScan
    val titleGenerate: String get() = nav.titleGenerate
    val titleHistory: String get() = nav.titleHistory
    val titleAiStudio: String get() = nav.titleAiStudio
    val titlePlayHub: String get() = nav.titlePlayHub
    val titleMap: String get() = nav.titleMap
    val openMapDesc: String get() = nav.openMapDesc

    // Auth & Guest Mode + Settings & Gates
    val authSubtitle: String get() = auth.authSubtitle
    val authFeatureCloudTitle: String get() = auth.authFeatureCloudTitle
    val authFeatureCloudSub: String get() = auth.authFeatureCloudSub
    val authFeatureAiTitle: String get() = auth.authFeatureAiTitle
    val authFeatureAiSub: String get() = auth.authFeatureAiSub
    val authFeaturePlayTitle: String get() = auth.authFeaturePlayTitle
    val authFeaturePlaySub: String get() = auth.authFeaturePlaySub
    val signInWithGoogle: String get() = auth.signInWithGoogle
    val connecting: String get() = auth.connecting
    val skipSignIn: String get() = auth.skipSignIn
    val limitedModeNote: String get() = auth.limitedModeNote
    val signOut: String get() = auth.signOut
    val guestBadge: String get() = auth.guestBadge
    val signedInBadge: String get() = auth.signedInBadge
    val settingsTitle: String get() = auth.settingsTitle
    val languageSectionTitle: String get() = auth.languageSectionTitle
    val languageSectionSubtitle: String get() = auth.languageSectionSubtitle
    val themeSectionTitle: String get() = auth.themeSectionTitle
    val themeSectionSubtitle: String get() = auth.themeSectionSubtitle
    val themeSystem: String get() = auth.themeSystem
    val themeLight: String get() = auth.themeLight
    val themeDark: String get() = auth.themeDark
    val cycleThemeDesc: String get() = auth.cycleThemeDesc
    val hapticSectionTitle: String get() = auth.hapticSectionTitle
    val hapticSectionSubtitle: String get() = auth.hapticSectionSubtitle
    val accountSectionTitle: String get() = auth.accountSectionTitle
    val close: String get() = auth.close
    val unlockAiTitle: String get() = auth.unlockAiTitle
    val unlockAiDesc: String get() = auth.unlockAiDesc
    val unlockPlayTitle: String get() = auth.unlockPlayTitle
    val unlockPlayDesc: String get() = auth.unlockPlayDesc
    val unlockCloudHistoryTitle: String get() = auth.unlockCloudHistoryTitle
    val unlockCloudHistoryDesc: String get() = auth.unlockCloudHistoryDesc
    val signInRequiredTag: String get() = auth.signInRequiredTag

    // Scan Tab
    val scanHeader: String get() = scan.scanHeader
    val toggleFlashDesc: String get() = scan.toggleFlashDesc
    val galleryPickDesc: String get() = scan.galleryPickDesc
    val cameraPermTitle: String get() = scan.cameraPermTitle
    val cameraPermDesc: String get() = scan.cameraPermDesc
    val grantPermission: String get() = scan.grantPermission
    val galleryDecodeTitle: String get() = scan.galleryDecodeTitle
    val ok: String get() = scan.ok
    val copy: String get() = scan.copy
    val copyToClipboard: String get() = scan.copyToClipboard
    val copiedToClipboard: String get() = scan.copiedToClipboard
    val copiedToast: String get() = scan.copiedToast
    val share: String get() = scan.share
    val shareQrTitle: String get() = scan.shareQrTitle
    val actionAddWifi: String get() = scan.actionAddWifi
    val actionSaveContact: String get() = scan.actionSaveContact
    val actionOpenSite: String get() = scan.actionOpenSite
    val actionCall: String get() = scan.actionCall
    val actionSendSms: String get() = scan.actionSendSms
    val actionSendEmail: String get() = scan.actionSendEmail
    val actionWebSearch: String get() = scan.actionWebSearch
    val actionOpenMap: String get() = scan.actionOpenMap
    val scanModeSingle: String get() = scan.scanModeSingle
    val scanModeBatch: String get() = scan.scanModeBatch
    val batchQueueTitle: String get() = scan.batchQueueTitle
    val batchCapturedSuffix: String get() = scan.batchCapturedSuffix
    val batchHintScanMore: String get() = scan.batchHintScanMore
    val batchAlreadyScanned: String get() = scan.batchAlreadyScanned
    val batchAddedPrefix: String get() = scan.batchAddedPrefix
    val batchCollectionNameLabel: String get() = scan.batchCollectionNameLabel
    val batchDefaultTitlePrefix: String get() = scan.batchDefaultTitlePrefix
    val saveCollectionBtn: String get() = scan.saveCollectionBtn
    val clearBatchBtn: String get() = scan.clearBatchBtn
    val batchSavedToast: String get() = scan.batchSavedToast
    val badgeBatch: String get() = scan.badgeBatch
    val batchItemsSuffix: String get() = scan.batchItemsSuffix
    val copyAllBtn: String get() = scan.copyAllBtn
    val shareAllBtn: String get() = scan.shareAllBtn

    // Generate Tab
    val selectQrType: String get() = generate.selectQrType
    val typeText: String get() = generate.typeText
    val typeUrl: String get() = generate.typeUrl
    val typeWifi: String get() = generate.typeWifi
    val typeContact: String get() = generate.typeContact
    val typePhone: String get() = generate.typePhone
    val typeEmail: String get() = generate.typeEmail
    val typeSms: String get() = generate.typeSms
    val typeLocation: String get() = generate.typeLocation
    val latitudeLabel: String get() = generate.latitudeLabel
    val longitudeLabel: String get() = generate.longitudeLabel
    val locationNameLabel: String get() = generate.locationNameLabel
    val useCurrentGpsBtn: String get() = generate.useCurrentGpsBtn
    val pickOnMapBtn: String get() = generate.pickOnMapBtn
    val enterDetails: String get() = generate.enterDetails
    val enterTextLabel: String get() = generate.enterTextLabel
    val enterTextHint: String get() = generate.enterTextHint
    val websiteUrlLabel: String get() = generate.websiteUrlLabel
    val wifiSsidLabel: String get() = generate.wifiSsidLabel
    val passwordLabel: String get() = generate.passwordLabel
    val securityTypeLabel: String get() = generate.securityTypeLabel
    val openNoPass: String get() = generate.openNoPass
    val fullNameLabel: String get() = generate.fullNameLabel
    val phoneNumberLabel: String get() = generate.phoneNumberLabel
    val emailLabel: String get() = generate.emailLabel
    val orgLabel: String get() = generate.orgLabel
    val emailAddressLabel: String get() = generate.emailAddressLabel
    val subjectLabel: String get() = generate.subjectLabel
    val bodyLabel: String get() = generate.bodyLabel
    val smsPhoneLabel: String get() = generate.smsPhoneLabel
    val smsMessageLabel: String get() = generate.smsMessageLabel
    val styleOptionsTitle: String get() = generate.styleOptionsTitle
    val fgColorLabel: String get() = generate.fgColorLabel
    val bgColorLabel: String get() = generate.bgColorLabel
    val eyeShapeLabel: String get() = generate.eyeShapeLabel
    val square: String get() = generate.square
    val rounded: String get() = generate.rounded
    val circle: String get() = generate.circle
    val leaf: String get() = generate.leaf
    val dotStyleLabel: String get() = generate.dotStyleLabel
    val squarePixels: String get() = generate.squarePixels
    val roundedDots: String get() = generate.roundedDots
    val circleDots: String get() = generate.circleDots
    val diamondDots: String get() = generate.diamondDots
    val customColorBtn: String get() = generate.customColorBtn
    val customColorTitle: String get() = generate.customColorTitle
    val hexColorLabel: String get() = generate.hexColorLabel
    val applyColorBtn: String get() = generate.applyColorBtn
    val swapColorsBtn: String get() = generate.swapColorsBtn
    val resetStyleBtn: String get() = generate.resetStyleBtn
    val lowContrastWarning: String get() = generate.lowContrastWarning
    val centerLogoLabel: String get() = generate.centerLogoLabel
    val none: String get() = generate.none
    val qrLogoCardTitle: String get() = generate.qrLogoCardTitle
    val uploadLogoBtn: String get() = generate.uploadLogoBtn
    val changeLogoBtn: String get() = generate.changeLogoBtn
    val removeLogoDesc: String get() = generate.removeLogoDesc
    val customLogoLabel: String get() = generate.customLogoLabel
    val logoShapeLabel: String get() = generate.logoShapeLabel
    val logoSizeLabel: String get() = generate.logoSizeLabel
    val logoScannableHint: String get() = generate.logoScannableHint
    val logoLoadErrorToast: String get() = generate.logoLoadErrorToast
    val createModeQr: String get() = generate.createModeQr
    val createModeBulkCsv: String get() = generate.createModeBulkCsv
    val createModeBarcode: String get() = generate.createModeBarcode
    val selectBarcodeFormat: String get() = generate.selectBarcodeFormat
    val barcodeValueLabel: String get() = generate.barcodeValueLabel
    val showBarcodeTextLabel: String get() = generate.showBarcodeTextLabel
    val fillSampleBtn: String get() = generate.fillSampleBtn
    val barcodeReadyTitle: String get() = generate.barcodeReadyTitle
    val enterBarcodePrompt: String get() = generate.enterBarcodePrompt
    val actionLookupProduct: String get() = generate.actionLookupProduct
    val typeBarcode: String get() = generate.typeBarcode
    val alignCodeHint: String get() = generate.alignCodeHint
    val qrReadyTitle: String get() = generate.qrReadyTitle
    val saveToHistoryBtn: String get() = generate.saveToHistoryBtn
    val savedToHistoryToast: String get() = generate.savedToHistoryToast
    val saveToGalleryBtn: String get() = generate.saveToGalleryBtn
    val savedToGalleryToast: String get() = generate.savedToGalleryToast
    val saveErrorToast: String get() = generate.saveErrorToast
    val shareBtn: String get() = generate.shareBtn
    val enterDetailsPrompt: String get() = generate.enterDetailsPrompt
    val bulkCsvHeaderTitle: String get() = generate.bulkCsvHeaderTitle
    val bulkCsvSubtitle: String get() = generate.bulkCsvSubtitle
    val bulkUploadCsvBtn: String get() = generate.bulkUploadCsvBtn
    val bulkLoadSampleBtn: String get() = generate.bulkLoadSampleBtn
    val bulkPasteCsvLabel: String get() = generate.bulkPasteCsvLabel
    val bulkPasteCsvHint: String get() = generate.bulkPasteCsvHint
    val bulkHasHeaderLabel: String get() = generate.bulkHasHeaderLabel
    val bulkContentColLabel: String get() = generate.bulkContentColLabel
    val bulkLabelColLabel: String get() = generate.bulkLabelColLabel
    val bulkNoLabelCol: String get() = generate.bulkNoLabelCol
    val bulkRowsDetectedPrefix: String get() = generate.bulkRowsDetectedPrefix
    val bulkRowsDetectedSuffix: String get() = generate.bulkRowsDetectedSuffix
    val bulkCollectionTitleLabel: String get() = generate.bulkCollectionTitleLabel
    val bulkGenerateAllBtn: String get() = generate.bulkGenerateAllBtn
    val bulkGeneratingProgress: String get() = generate.bulkGeneratingProgress
    val bulkGeneratedCountSuffix: String get() = generate.bulkGeneratedCountSuffix
    val bulkSaveAllGalleryBtn: String get() = generate.bulkSaveAllGalleryBtn
    val bulkSaveAllHistoryBtn: String get() = generate.bulkSaveAllHistoryBtn
    val bulkShareZipBtn: String get() = generate.bulkShareZipBtn
    val bulkClearBtn: String get() = generate.bulkClearBtn
    val bulkSavedGalleryPrefix: String get() = generate.bulkSavedGalleryPrefix
    val bulkSavedHistoryToast: String get() = generate.bulkSavedHistoryToast
    val bulkEmptyCsvToast: String get() = generate.bulkEmptyCsvToast
    val bulkCsvLoadErrorToast: String get() = generate.bulkCsvLoadErrorToast
    val bulkFileLoadedToast: String get() = generate.bulkFileLoadedToast
    val bulkDownloadOneDesc: String get() = generate.bulkDownloadOneDesc
    val bulkShareOneDesc: String get() = generate.bulkShareOneDesc
    val bulkTapToPreviewHint: String get() = generate.bulkTapToPreviewHint

    // History Tab
    val cloudSyncTab: String get() = history.cloudSyncTab
    val localStorageTab: String get() = history.localStorageTab
    val searchHistoryHint: String get() = history.searchHistoryHint
    val filterAll: String get() = history.filterAll
    val filterScanned: String get() = history.filterScanned
    val filterGenerated: String get() = history.filterGenerated
    val filterPanelLabel: String get() = history.filterPanelLabel
    val codeTypeFilterLabel: String get() = history.codeTypeFilterLabel
    val dateFilterLabel: String get() = history.dateFilterLabel
    val allTypes: String get() = history.allTypes
    val dateAny: String get() = history.dateAny
    val dateToday: String get() = history.dateToday
    val dateLast7Days: String get() = history.dateLast7Days
    val dateLast30Days: String get() = history.dateLast30Days
    val datePickCustom: String get() = history.datePickCustom
    val resetFiltersBtn: String get() = history.resetFiltersBtn
    val clearLocalTitle: String get() = history.clearLocalTitle
    val clearLocalDesc: String get() = history.clearLocalDesc
    val yesClear: String get() = history.yesClear
    val cancel: String get() = history.cancel
    val localClearedToast: String get() = history.localClearedToast
    val noHistoryFound: String get() = history.noHistoryFound
    val noMatchingResults: String get() = history.noMatchingResults
    val emptyHistoryHint: String get() = history.emptyHistoryHint
    val tryAnotherQuery: String get() = history.tryAnotherQuery
    val badgeGenerated: String get() = history.badgeGenerated
    val badgeScanned: String get() = history.badgeScanned
    val typePrefix: String get() = history.typePrefix
    val datePrefix: String get() = history.datePrefix
    val deleteDesc: String get() = history.deleteDesc
    val syncStatusActive: String get() = history.syncStatusActive
    val syncNowBtn: String get() = history.syncNowBtn
    val syncingText: String get() = history.syncingText
    val allSyncedText: String get() = history.allSyncedText
    val localPendingSuffix: String get() = history.localPendingSuffix
    val syncedAcrossDevicesSuffix: String get() = history.syncedAcrossDevicesSuffix
    val syncedSuccessToast: String get() = history.syncedSuccessToast
    val clearCloudTitle: String get() = history.clearCloudTitle
    val clearCloudDesc: String get() = history.clearCloudDesc
    val cloudClearedToast: String get() = history.cloudClearedToast
    val saveToLocalDesc: String get() = history.saveToLocalDesc
    val savedLocallyToast: String get() = history.savedLocallyToast
    val syncedBadgeDesc: String get() = history.syncedBadgeDesc
    val pendingSyncBadgeDesc: String get() = history.pendingSyncBadgeDesc

    // AI Studio
    val aiSubChat: String get() = ai.aiSubChat
    val aiSubImage: String get() = ai.aiSubImage
    val aiSubVoice: String get() = ai.aiSubVoice
    val aiSubSaved: String get() = ai.aiSubSaved
    val clearChatDesc: String get() = ai.clearChatDesc
    val chatPlaceholderNormal: String get() = ai.chatPlaceholderNormal
    val chatPlaceholderSearch: String get() = ai.chatPlaceholderSearch
    val chatPlaceholderMaps: String get() = ai.chatPlaceholderMaps
    val thinking: String get() = ai.thinking
    val sourcesLabel: String get() = ai.sourcesLabel
    val makeQrBtn: String get() = ai.makeQrBtn
    val saveCloudBtn: String get() = ai.saveCloudBtn
    val savedCloudToast: String get() = ai.savedCloudToast
    val savedNotesEmpty: String get() = ai.savedNotesEmpty
    val imageStudioTitle: String get() = ai.imageStudioTitle
    val imageStudioSubtitle: String get() = ai.imageStudioSubtitle
    val editModeActive: String get() = ai.editModeActive
    val editModeSubtitle: String get() = ai.editModeSubtitle
    val imagePromptLabel: String get() = ai.imagePromptLabel
    val imageEditPromptLabel: String get() = ai.imageEditPromptLabel
    val imagePromptHint: String get() = ai.imagePromptHint
    val pickPhotoBtn: String get() = ai.pickPhotoBtn
    val generateImageBtn: String get() = ai.generateImageBtn
    val editImageBtn: String get() = ai.editImageBtn
    val generatedImagePlaceholder: String get() = ai.generatedImagePlaceholder
    val generatingImageProgress: String get() = ai.generatingImageProgress
    val editThisImageBtn: String get() = ai.editThisImageBtn
    val saveGalleryBtn: String get() = ai.saveGalleryBtn
    val liveVoiceTitle: String get() = ai.liveVoiceTitle
    val liveVoiceSubtitle: String get() = ai.liveVoiceSubtitle
    val tapToStartVoice: String get() = ai.tapToStartVoice
    val connectingLive: String get() = ai.connectingLive
    val liveActiveSpeak: String get() = ai.liveActiveSpeak
    val audioTranscribeTitle: String get() = ai.audioTranscribeTitle
    val audioTranscribeSubtitle: String get() = ai.audioTranscribeSubtitle
    val recordAudioBtn: String get() = ai.recordAudioBtn
    val stopAndTranscribeBtn: String get() = ai.stopAndTranscribeBtn
    val transcribingBtn: String get() = ai.transcribingBtn
    val recordingActiveHint: String get() = ai.recordingActiveHint
    val transcribingProgress: String get() = ai.transcribingProgress
    val makeTranscriptQrBtn: String get() = ai.makeTranscriptQrBtn

    // Play Hub
    val playSubGame: String get() = play.playSubGame
    val playSub3D: String get() = play.playSub3D
    val playSubMaps: String get() = play.playSubMaps
    val scoreLabel: String get() = play.scoreLabel
    val levelLabel: String get() = play.levelLabel
    val bestLabel: String get() = play.bestLabel
    val gamePaused: String get() = play.gamePaused
    val gameOver: String get() = play.gameOver
    val gameTitleDesc: String get() = play.gameTitleDesc
    val gameOverSaved: String get() = play.gameOverSaved
    val startGameBtn: String get() = play.startGameBtn
    val resumeGameBtn: String get() = play.resumeGameBtn
    val playAgainBtn: String get() = play.playAgainBtn
    val cloudTopScores: String get() = play.cloudTopScores
    val noScoresYet: String get() = play.noScoresYet
    val loading: String get() = play.loading
    val scene3dTitle: String get() = play.scene3dTitle
    val scene3dSubtitle: String get() = play.scene3dSubtitle
    val spinChip: String get() = play.spinChip
    val wireChip: String get() = play.wireChip
    val zoomLabel: String get() = play.zoomLabel
    val mapsFinderTitle: String get() = play.mapsFinderTitle
    val fetchingLocation: String get() = play.fetchingLocation
    val grantLocPrompt: String get() = play.grantLocPrompt
    val allowBtn: String get() = play.allowBtn
    val mapsSearchHint: String get() = play.mapsSearchHint
    val mapsIdleHint: String get() = play.mapsIdleHint
    val mapTapToPinHint: String get() = play.mapTapToPinHint
    val mapDroppedPin: String get() = play.mapDroppedPin
    val mapDirectionsBtn: String get() = play.mapDirectionsBtn
    val mapCreateQrBtn: String get() = play.mapCreateQrBtn
    val mapLayerStreets: String get() = play.mapLayerStreets
    val mapLayerClassic: String get() = play.mapLayerClassic
    val mapLayerDark: String get() = play.mapLayerDark
    val mapNoSearchResults: String get() = play.mapNoSearchResults
    val mapSearchFailed: String get() = play.mapSearchFailed
    val mapCurrentLocation: String get() = play.mapCurrentLocation
}

private val EnglishStrings = AppStrings(
    isHindi = false,
    nav = NavStrings(
        tabScan = "Scan",
        tabGenerate = "Create",
        tabHistory = "History",
        tabAiStudio = "AI Studio",
        tabPlayHub = "Play Hub",
        titleScan = "QR Scanner",
        titleGenerate = "Create QR Code",
        titleHistory = "QR History",
        titleAiStudio = "Gemini AI Studio",
        titlePlayHub = "Play • 3D • Maps",
        titleMap = "Interactive Map",
        openMapDesc = "Open Map"
    ),
    auth = AuthSettingsStrings(
        authSubtitle = "Scan, create, cloud sync, Gemini AI Studio, 3D & Arcade — all in one app",
        authFeatureCloudTitle = "Cloud History & Sync",
        authFeatureCloudSub = "Securely sync your QR codes, AI notes, and high scores",
        authFeatureAiTitle = "Gemini AI + Search + Maps + Live",
        authFeatureAiSub = "Multi-model chat, image studio, live voice & audio transcription",
        authFeaturePlayTitle = "2D Arcade Game & 3D Studio",
        authFeaturePlaySub = "Play QR Neon Dash, explore 3D Holo-Cube & Google Maps places",
        signInWithGoogle = "Sign in with Google",
        connecting = "Connecting...",
        skipSignIn = "Skip Sign-In (Limited Mode)",
        limitedModeNote = "Limited Mode lets you scan, create, and save QR codes locally. Sign in with Google to unlock AI Studio, Cloud Sync, 3D & Arcade.",
        signOut = "Sign Out",
        guestBadge = "Limited Guest Mode (Local QR Only)",
        signedInBadge = "Signed in • Full Access Unlocked",
        settingsTitle = "Settings",
        languageSectionTitle = "App Language",
        languageSectionSubtitle = "Default is English. Switch anytime between English and Hindi.",
        themeSectionTitle = "App Theme",
        themeSectionSubtitle = "Choose Light, Dark, or follow System default.",
        themeSystem = "System",
        themeLight = "Light",
        themeDark = "Dark",
        cycleThemeDesc = "Switch Theme",
        hapticSectionTitle = "Haptic Feedback",
        hapticSectionSubtitle = "Vibrate on successful scans and code generation",
        accountSectionTitle = "Account & Access",
        close = "Close",
        unlockAiTitle = "Sign in to unlock Gemini AI Studio",
        unlockAiDesc = "Access multi-model Gemini chat, Google Search & Maps grounding, Image Studio, Live Voice, Audio Transcription, and Cloud Notes by signing in with Google.",
        unlockPlayTitle = "Sign in to unlock Play • 3D • Maps",
        unlockPlayDesc = "Access the QR Neon Dash 2D game with Cloud Leaderboard, interactive 3D Holo-Cube Studio, and Google Maps Place Explorer by signing in with Google.",
        unlockCloudHistoryTitle = "Sign in to sync Cloud History",
        unlockCloudHistoryDesc = "You are in Limited Guest Mode. Your scans and created QR codes are saved locally on this device. Sign in with Google to sync across devices.",
        signInRequiredTag = "Google Sign-In Required"
    ),
    scan = ScanStrings(
        scanHeader = "QR Master",
        toggleFlashDesc = "Toggle Flashlight",
        galleryPickDesc = "Pick from Gallery",
        cameraPermTitle = "Camera Permission Required",
        cameraPermDesc = "Please grant camera permission to scan QR codes and barcodes.",
        grantPermission = "Grant Permission",
        galleryDecodeTitle = "Gallery Scan",
        ok = "OK",
        copy = "Copy",
        copyToClipboard = "Copy to Clipboard",
        copiedToClipboard = "Copied to Clipboard!",
        copiedToast = "Copied to clipboard!",
        share = "Share",
        shareQrTitle = "Share QR Code",
        actionAddWifi = "Join Wi-Fi",
        actionSaveContact = "Save Contact",
        actionOpenSite = "Open Website",
        actionCall = "Call",
        actionSendSms = "Send SMS",
        actionSendEmail = "Send Email",
        actionWebSearch = "Web Search",
        actionOpenMap = "Open on Map",
        scanModeSingle = "Single",
        scanModeBatch = "Batch",
        batchQueueTitle = "Batch Queue",
        batchCapturedSuffix = "scanned",
        batchHintScanMore = "Scan multiple QR codes consecutively...",
        batchAlreadyScanned = "Already in batch",
        batchAddedPrefix = "Added:",
        batchCollectionNameLabel = "Collection Name",
        batchDefaultTitlePrefix = "Batch Scan",
        saveCollectionBtn = "Save Collection",
        clearBatchBtn = "Clear",
        batchSavedToast = "Batch collection saved to history!",
        badgeBatch = "Batch",
        batchItemsSuffix = "items",
        copyAllBtn = "Copy All",
        shareAllBtn = "Share All"
    ),
    generate = GenerateStrings(
        selectQrType = "Choose QR Code Type:",
        typeText = "Text",
        typeUrl = "Website",
        typeWifi = "Wi-Fi",
        typeContact = "Contact",
        typePhone = "Phone",
        typeEmail = "Email",
        typeSms = "SMS",
        typeLocation = "Location",
        latitudeLabel = "Latitude",
        longitudeLabel = "Longitude",
        locationNameLabel = "Place Name (Optional)",
        useCurrentGpsBtn = "Use GPS",
        pickOnMapBtn = "Pick on Map",
        enterDetails = "Enter Details",
        enterTextLabel = "Enter Text",
        enterTextHint = "Write any message or text here...",
        websiteUrlLabel = "Website URL",
        wifiSsidLabel = "Wi-Fi Name (SSID)",
        passwordLabel = "Password",
        securityTypeLabel = "Security Type:",
        openNoPass = "Open (No Pass)",
        fullNameLabel = "Full Name",
        phoneNumberLabel = "Phone Number",
        emailLabel = "Email",
        orgLabel = "Organization / Company",
        emailAddressLabel = "Email Address",
        subjectLabel = "Subject",
        bodyLabel = "Message Body",
        smsPhoneLabel = "Phone Number (for SMS)",
        smsMessageLabel = "SMS Message",
        styleOptionsTitle = "Customize QR Style",
        fgColorLabel = "Foreground Color:",
        bgColorLabel = "Background Color:",
        eyeShapeLabel = "Finder Eye Shape:",
        square = "Square",
        rounded = "Rounded",
        circle = "Circle",
        leaf = "Leaf",
        dotStyleLabel = "Pixel Dots Pattern:",
        squarePixels = "Square Pixels",
        roundedDots = "Rounded Dots",
        circleDots = "Circle Dots",
        diamondDots = "Diamonds",
        customColorBtn = "Custom",
        customColorTitle = "Pick Custom Color",
        hexColorLabel = "Hex Color (#RRGGBB)",
        applyColorBtn = "Apply",
        swapColorsBtn = "Swap",
        resetStyleBtn = "Reset",
        lowContrastWarning = "Low contrast between foreground and background colors may make this QR harder to scan.",
        centerLogoLabel = "Center Branding Logo:",
        none = "None",
        qrLogoCardTitle = "Logo Inside QR (Image or Icon)",
        uploadLogoBtn = "Upload Logo",
        changeLogoBtn = "Change Logo",
        removeLogoDesc = "Remove custom logo",
        customLogoLabel = "Custom",
        logoShapeLabel = "Logo Shape:",
        logoSizeLabel = "Logo Size:",
        logoScannableHint = "High (H) error correction keeps your QR scannable with a logo",
        logoLoadErrorToast = "Could not load selected logo image.",
        createModeQr = "QR Code",
        createModeBulkCsv = "Bulk CSV",
        createModeBarcode = "Barcodes",
        selectBarcodeFormat = "Choose Barcode Format:",
        barcodeValueLabel = "Barcode Value / Data",
        showBarcodeTextLabel = "Show text below barcode",
        fillSampleBtn = "Sample",
        barcodeReadyTitle = "Your Barcode is Ready!",
        enterBarcodePrompt = "Select a format and enter valid data to generate your barcode",
        actionLookupProduct = "Search Online",
        typeBarcode = "Barcode",
        alignCodeHint = "Align QR code or any barcode within the frame",
        qrReadyTitle = "Your QR Code is Ready!",
        saveToHistoryBtn = "Save to History",
        savedToHistoryToast = "Saved to history!",
        saveToGalleryBtn = "Save",
        savedToGalleryToast = "Saved to Gallery!",
        saveErrorToast = "Could not save image.",
        shareBtn = "Share",
        enterDetailsPrompt = "Enter details above to generate your QR code",
        bulkCsvHeaderTitle = "Bulk QR Generator (CSV)",
        bulkCsvSubtitle = "Import a .csv file or paste CSV rows to generate styled QR codes all at once.",
        bulkUploadCsvBtn = "Upload CSV",
        bulkLoadSampleBtn = "Sample CSV",
        bulkPasteCsvLabel = "CSV Data (paste or edit rows)",
        bulkPasteCsvHint = "label,content\nMy Site,https://example.com",
        bulkHasHeaderLabel = "First row is header",
        bulkContentColLabel = "QR Content Column",
        bulkLabelColLabel = "Title / Label Column",
        bulkNoLabelCol = "Auto",
        bulkRowsDetectedPrefix = "Ready:",
        bulkRowsDetectedSuffix = "rows queued (max 200)",
        bulkCollectionTitleLabel = "Bulk Collection Name (Optional)",
        bulkGenerateAllBtn = "Generate Bulk QR Codes",
        bulkGeneratingProgress = "Generating QR codes...",
        bulkGeneratedCountSuffix = "QR codes generated",
        bulkSaveAllGalleryBtn = "Save All",
        bulkSaveAllHistoryBtn = "Save History",
        bulkShareZipBtn = "Share ZIP",
        bulkClearBtn = "Clear",
        bulkSavedGalleryPrefix = "Saved to Gallery:",
        bulkSavedHistoryToast = "Bulk QR collection saved to history!",
        bulkEmptyCsvToast = "Upload a CSV file or enter valid rows first.",
        bulkCsvLoadErrorToast = "Could not read CSV file (max 2 MB UTF-8).",
        bulkFileLoadedToast = "CSV loaded:",
        bulkDownloadOneDesc = "Save QR image",
        bulkShareOneDesc = "Share QR image",
        bulkTapToPreviewHint = "Tap any QR card to enlarge, save, or share"
    ),
    history = HistoryStrings(
        cloudSyncTab = "Cloud Sync",
        localStorageTab = "Local Device",
        searchHistoryHint = "Search content, date, or type...",
        filterAll = "All",
        filterScanned = "Scanned",
        filterGenerated = "Created",
        filterPanelLabel = "Filters",
        codeTypeFilterLabel = "Code Type:",
        dateFilterLabel = "Date:",
        allTypes = "All Types",
        dateAny = "Any Date",
        dateToday = "Today",
        dateLast7Days = "Last 7 Days",
        dateLast30Days = "Last 30 Days",
        datePickCustom = "Pick Date",
        resetFiltersBtn = "Reset Filters",
        clearLocalTitle = "Clear Local History?",
        clearLocalDesc = "Do you want to delete all locally saved QR codes on this device?",
        yesClear = "Yes, Clear All",
        cancel = "Cancel",
        localClearedToast = "Local history cleared!",
        noHistoryFound = "No history yet",
        noMatchingResults = "No matching results",
        emptyHistoryHint = "Scanned and created QR codes will appear here.",
        tryAnotherQuery = "Try changing your search query or filter.",
        badgeGenerated = "Created",
        badgeScanned = "Scanned",
        typePrefix = "Type:",
        datePrefix = "Date:",
        deleteDesc = "Delete",
        syncStatusActive = "Real-Time Cloud Sync Active",
        syncNowBtn = "Sync Now",
        syncingText = "Syncing local scans to Firestore...",
        allSyncedText = "All local scans backed up",
        localPendingSuffix = "local pending",
        syncedAcrossDevicesSuffix = "synced across devices",
        syncedSuccessToast = "Cloud sync complete!",
        clearCloudTitle = "Clear Cloud History?",
        clearCloudDesc = "This will permanently delete all QR history synced to your Google account across all devices.",
        cloudClearedToast = "Cloud history cleared!",
        saveToLocalDesc = "Save to device",
        savedLocallyToast = "Saved to local device!",
        syncedBadgeDesc = "Synced to Cloud",
        pendingSyncBadgeDesc = "Pending Cloud Sync"
    ),
    ai = AiStudioStrings(
        aiSubChat = "Chat + Search",
        aiSubImage = "Image Studio",
        aiSubVoice = "Voice • Audio",
        aiSubSaved = "Saved Notes",
        clearChatDesc = "Reset Chat",
        chatPlaceholderNormal = "Ask Gemini anything...",
        chatPlaceholderSearch = "Search live web info...",
        chatPlaceholderMaps = "Find nearby places, cafes, or addresses...",
        thinking = "Thinking...",
        sourcesLabel = "Sources:",
        makeQrBtn = "Create QR",
        saveCloudBtn = "Save",
        savedCloudToast = "Saved to Cloud!",
        savedNotesEmpty = "AI notes saved from Chat or Transcription will appear here.",
        imageStudioTitle = "Gemini Nano Banana 2.1 Image Studio",
        imageStudioSubtitle = "Generate new images from text prompts or edit a picked photo using AI.",
        editModeActive = "Image Edit Mode Active",
        editModeSubtitle = "Your prompt will transform this image",
        imagePromptLabel = "Describe the image to create...",
        imageEditPromptLabel = "Describe the changes to make...",
        imagePromptHint = "e.g. A futuristic neon QR temple in cyber forest, 4k studio lighting",
        pickPhotoBtn = "Pick Photo",
        generateImageBtn = "Generate",
        editImageBtn = "Edit Image",
        generatedImagePlaceholder = "Generated AI image will appear here",
        generatingImageProgress = "Gemini is creating your image (may take 30-60s)...",
        editThisImageBtn = "Edit This",
        saveGalleryBtn = "Save Image",
        liveVoiceTitle = "Gemini Live Voice Chat",
        liveVoiceSubtitle = "Talk with Gemini in real time using bidirectional voice (gemini-3.1-flash-live-preview)",
        tapToStartVoice = "Tap to start speaking",
        connectingLive = "Connecting to Live session...",
        liveActiveSpeak = "Live conversation active — speak now!",
        audioTranscribeTitle = "Audio Transcription (Speech to Text)",
        audioTranscribeSubtitle = "Record audio from your microphone and get an accurate transcript and summary from Gemini.",
        recordAudioBtn = "Record Audio",
        stopAndTranscribeBtn = "Stop & Transcribe",
        transcribingBtn = "Transcribing...",
        recordingActiveHint = "Recording in progress... tap above to finish.",
        transcribingProgress = "Gemini is converting your audio to text...",
        makeTranscriptQrBtn = "Create QR from Transcript"
    ),
    play = PlayHubStrings(
        playSubGame = "2D Game",
        playSub3D = "3D Studio",
        playSubMaps = "Maps Explorer",
        scoreLabel = "Score",
        levelLabel = "Lvl",
        bestLabel = "Best",
        gamePaused = "Game Paused",
        gameOver = "Game Over!",
        gameTitleDesc = "Swipe or use the D-Pad to collect green QR blocks. Avoid walls and red firewalls!",
        gameOverSaved = "Saved to Cloud Leaderboard!",
        startGameBtn = "Start Game",
        resumeGameBtn = "Resume",
        playAgainBtn = "Play Again",
        cloudTopScores = "Cloud Top Scores",
        noScoresYet = "No scores yet",
        loading = "Loading...",
        scene3dTitle = "3D QR Holo-Cube Studio",
        scene3dSubtitle = "Drag anywhere on the viewport to rotate in 3D",
        spinChip = "Spin",
        wireChip = "Wire",
        zoomLabel = "Zoom",
        mapsFinderTitle = "Google Maps Place Explorer",
        fetchingLocation = "Fetching GPS location...",
        grantLocPrompt = "Allow location for nearby recommendations",
        allowBtn = "Allow",
        mapsSearchHint = "Search nearby cafes, parks, stations...",
        mapsIdleHint = "Discover places on the interactive map and turn any location into a scannable QR code.",
        mapTapToPinHint = "Tap anywhere on the map to drop a pin",
        mapDroppedPin = "Selected Pin",
        mapDirectionsBtn = "Directions",
        mapCreateQrBtn = "Location QR",
        mapLayerStreets = "Streets",
        mapLayerClassic = "OSM",
        mapLayerDark = "Night",
        mapNoSearchResults = "No matching places found.",
        mapSearchFailed = "Could not search places. Check internet connection.",
        mapCurrentLocation = "My GPS Location"
    )
)

private val HindiStrings = AppStrings(
    isHindi = true,
    nav = NavStrings(
        tabScan = "स्कैन",
        tabGenerate = "बनाएं",
        tabHistory = "इतिहास",
        tabAiStudio = "AI स्टूडियो",
        tabPlayHub = "खेल • 3D",
        titleScan = "QR स्कैनर",
        titleGenerate = "QR कोड बनाएं",
        titleHistory = "QR इतिहास",
        titleAiStudio = "Gemini AI स्टूडियो",
        titlePlayHub = "खेल • 3D • मैप्स",
        titleMap = "इंटरैक्टिव मैप",
        openMapDesc = "मैप खोलें"
    ),
    auth = AuthSettingsStrings(
        authSubtitle = "स्कैन, जेनरेट, क्लाउड सिंक, Gemini AI स्टूडियो, 3D और गेम्स — एक ही ऐप में",
        authFeatureCloudTitle = "क्लाउड इतिहास और सिंक",
        authFeatureCloudSub = "आपके सभी QR कोड, AI नोट्स और स्कोर सुरक्षित सिंक होते हैं",
        authFeatureAiTitle = "Gemini AI + Search + Maps + Live",
        authFeatureAiSub = "चैट, इमेज स्टूडियो, वॉइस बातचीत और ऑडियो ट्रांसक्रिप्शन",
        authFeaturePlayTitle = "2D आर्केड गेम और 3D दृश्य",
        authFeaturePlaySub = "QR Neon Dash खेलें, 3D होलो-क्यूब और Google Maps देखें",
        signInWithGoogle = "Google से साइन इन करें",
        connecting = "कनेक्ट हो रहा है...",
        skipSignIn = "बिना साइन इन जारी रखें (सीमित मोड)",
        limitedModeNote = "सीमित मोड में आप लोकल QR स्कैन और निर्माण कर सकते हैं। AI स्टूडियो, क्लाउड सिंक, 3D और गेम्स के लिए Google साइन इन करें।",
        signOut = "साइन आउट",
        guestBadge = "सीमित गेस्ट मोड (केवल लोकल QR)",
        signedInBadge = "साइन इन • सभी फीचर्स अनलॉक",
        settingsTitle = "सेटिंग्स",
        languageSectionTitle = "ऐप की भाषा",
        languageSectionSubtitle = "डिफ़ॉल्ट भाषा English है। आप कभी भी English और हिन्दी बदल सकते हैं।",
        themeSectionTitle = "ऐप थीम",
        themeSectionSubtitle = "लाइट, डार्क या सिस्टम डिफ़ॉल्ट मोड चुनें।",
        themeSystem = "सिस्टम",
        themeLight = "लाइट",
        themeDark = "डार्क",
        cycleThemeDesc = "थीम बदलें",
        hapticSectionTitle = "हैप्टिक वाइब्रेशन",
        hapticSectionSubtitle = "सफल स्कैन और कोड बनने पर वाइब्रेट करें",
        accountSectionTitle = "खाता और एक्सेस",
        close = "बंद करें",
        unlockAiTitle = "Gemini AI स्टूडियो के लिए साइन इन करें",
        unlockAiDesc = "मल्टी-मॉडल Gemini चैट, Google Search और Maps ग्राउंडिंग, इमेज स्टूडियो, लाइव वॉइस और ऑडियो ट्रांसक्रिप्शन अनलॉक करने के लिए Google से साइन इन करें।",
        unlockPlayTitle = "खेल • 3D • मैप्स के लिए साइन इन करें",
        unlockPlayDesc = "QR Neon Dash 2D गेम, क्लाउड लीडरबोर्ड, इंटरैक्टिव 3D होलो-क्यूब और Google Maps एक्सप्लोरर अनलॉक करने के लिए Google से साइन इन करें।",
        unlockCloudHistoryTitle = "क्लाउड सिंक के लिए साइन इन करें",
        unlockCloudHistoryDesc = "आप अभी सीमित गेस्ट मोड में हैं। आपके QR कोड केवल इस डिवाइस पर सेव हो रहे हैं। क्लाउड सिंक के लिए Google से साइन इन करें।",
        signInRequiredTag = "Google साइन-इन आवश्यक"
    ),
    scan = ScanStrings(
        scanHeader = "QR Master",
        toggleFlashDesc = "फ़्लैश चालू/बंद करें",
        galleryPickDesc = "गैलरी से चुनें",
        cameraPermTitle = "कैमरा अनुमति आवश्यक है",
        cameraPermDesc = "QR कोड स्कैन करने के लिए कृपया कैमरा अनुमति प्रदान करें।",
        grantPermission = "अनुमति दें",
        galleryDecodeTitle = "गैलरी स्कैन",
        ok = "ठीक है",
        copy = "कॉपी",
        copyToClipboard = "क्लिपबोर्ड पर कॉपी करें",
        copiedToClipboard = "क्लिपबोर्ड पर कॉपी हो गया!",
        copiedToast = "क्लिपबोर्ड में कॉपी किया गया!",
        share = "शेयर",
        shareQrTitle = "QR कोड शेयर करें",
        actionAddWifi = "वाइ-फाइ जोड़ें",
        actionSaveContact = "संपर्क सहेजें",
        actionOpenSite = "वेबसाइट खोलें",
        actionCall = "कॉल करें",
        actionSendSms = "SMS भेजें",
        actionSendEmail = "ईमेल भेजें",
        actionWebSearch = "वेब खोजें",
        actionOpenMap = "मैप पर देखें",
        scanModeSingle = "सिंगल",
        scanModeBatch = "बैच",
        batchQueueTitle = "बैच क्यू",
        batchCapturedSuffix = "स्कैन हुए",
        batchHintScanMore = "एक के बाद एक कई QR कोड स्कैन करें...",
        batchAlreadyScanned = "पहले से बैच में है",
        batchAddedPrefix = "जोड़ा गया:",
        batchCollectionNameLabel = "कलेक्शन का नाम",
        batchDefaultTitlePrefix = "बैच स्कैन",
        saveCollectionBtn = "कलेक्शन सहेजें",
        clearBatchBtn = "साफ़ करें",
        batchSavedToast = "बैच कलेक्शन इतिहास में सहेजा गया!",
        badgeBatch = "बैच",
        batchItemsSuffix = "आइटम",
        copyAllBtn = "सभी कॉपी",
        shareAllBtn = "सभी शेयर"
    ),
    generate = GenerateStrings(
        selectQrType = "QR कोड का प्रकार चुनें:",
        typeText = "टेक्स्ट",
        typeUrl = "वेबसाइट",
        typeWifi = "वाइ-फाइ",
        typeContact = "संपर्क",
        typePhone = "फ़ोन नंबर",
        typeEmail = "ईमेल",
        typeSms = "एसएमएस",
        typeLocation = "स्थान (Map)",
        latitudeLabel = "अक्षांश (Latitude)",
        longitudeLabel = "देशांतर (Longitude)",
        locationNameLabel = "स्थान का नाम (वैकल्पिक)",
        useCurrentGpsBtn = "मेरा GPS",
        pickOnMapBtn = "मैप से चुनें",
        enterDetails = "विवरण भरें",
        enterTextLabel = "टेक्स्ट दर्ज करें",
        enterTextHint = "यहाँ कोई भी संदेश या टेक्स्ट लिखें...",
        websiteUrlLabel = "वेबसाइट URL",
        wifiSsidLabel = "वाइ-फाइ नाम (SSID)",
        passwordLabel = "पासवर्ड",
        securityTypeLabel = "सुरक्षा प्रकार:",
        openNoPass = "खुला (No Pass)",
        fullNameLabel = "पूरा नाम",
        phoneNumberLabel = "फ़ोन नंबर",
        emailLabel = "ईमेल",
        orgLabel = "संगठन/कंपनी",
        emailAddressLabel = "ईमेल पता",
        subjectLabel = "विषय",
        bodyLabel = "सन्देश",
        smsPhoneLabel = "फ़ोन नंबर (SMS के लिए)",
        smsMessageLabel = "एसएमएस सन्देश",
        styleOptionsTitle = "QR कोड को सजाएं (Style Options)",
        fgColorLabel = "मुख्य रंग (Foreground Color):",
        bgColorLabel = "पृष्ठभूमि का रंग (Background Color):",
        eyeShapeLabel = "कोने की शैलियाँ (Finder Eye Shape):",
        square = "चौकोर",
        rounded = "गोल किनारे",
        circle = "गोलाकार",
        leaf = "पत्ती (Leaf)",
        dotStyleLabel = "पिक्सेल पैटर्न (Pattern Style):",
        squarePixels = "चौकोर पिक्सेल",
        roundedDots = "गोल बिंदु",
        circleDots = "गोल डॉट्स",
        diamondDots = "हीरा (Diamond)",
        customColorBtn = "कस्टम",
        customColorTitle = "कस्टम रंग चुनें",
        hexColorLabel = "हेक्स कोड (#RRGGBB)",
        applyColorBtn = "लागू करें",
        swapColorsBtn = "अदला-बदली",
        resetStyleBtn = "रीसेट",
        lowContrastWarning = "रंगों में कम कंट्रास्ट होने से यह QR स्कैन करने में कठिनाई हो सकती है।",
        centerLogoLabel = "बीच का लोगो (Center Logo):",
        none = "कोई नहीं",
        qrLogoCardTitle = "QR के बीच में लोगो (इमेज या आइकन)",
        uploadLogoBtn = "लोगो चुनें",
        changeLogoBtn = "लोगो बदलें",
        removeLogoDesc = "कस्टम लोगो हटाएं",
        customLogoLabel = "कस्टम",
        logoShapeLabel = "लोगो का आकार:",
        logoSizeLabel = "लोगो का साइज़:",
        logoScannableHint = "High (H) एरर करेक्शन लोगो के साथ भी QR को आसानी से स्कैन होने देता है",
        logoLoadErrorToast = "चुनी गई लोगो इमेज लोड नहीं हो सकी।",
        createModeQr = "QR कोड",
        createModeBulkCsv = "बल्क CSV",
        createModeBarcode = "बारकोड",
        selectBarcodeFormat = "बारकोड का प्रकार चुनें:",
        barcodeValueLabel = "बारकोड वैल्यू / डेटा",
        showBarcodeTextLabel = "बारकोड के नीचे टेक्स्ट दिखाएं",
        fillSampleBtn = "उदाहरण",
        barcodeReadyTitle = "आपका बारकोड तैयार है!",
        enterBarcodePrompt = "बारकोड बनाने के लिए ऊपर प्रकार चुनें और मान्य डेटा लिखें",
        actionLookupProduct = "ऑनलाइन खोजें",
        typeBarcode = "बारकोड",
        alignCodeHint = "QR कोड या कोई भी बारकोड फ्रेम में रखें",
        qrReadyTitle = "आपका QR कोड तैयार है!",
        saveToHistoryBtn = "इतिहास में सुरक्षित करें",
        savedToHistoryToast = "इतिहास में सहेज लिया गया!",
        saveToGalleryBtn = "सहेजें",
        savedToGalleryToast = "गैलरी में सहेज लिया गया!",
        saveErrorToast = "सहेजने में त्रुटि!",
        shareBtn = "शेयर करें",
        enterDetailsPrompt = "QR कोड बनाने के लिए ऊपर विवरण लिखें",
        bulkCsvHeaderTitle = "बल्क QR जनरेटर (CSV)",
        bulkCsvSubtitle = "एक साथ कई QR कोड बनाने के लिए .csv फ़ाइल चुनें या CSV पंक्तियाँ पेस्ट करें।",
        bulkUploadCsvBtn = "CSV अपलोड करें",
        bulkLoadSampleBtn = "सैंपल CSV",
        bulkPasteCsvLabel = "CSV डेटा (पेस्ट या संपादित करें)",
        bulkPasteCsvHint = "label,content\nMy Site,https://example.com",
        bulkHasHeaderLabel = "पहली पंक्ति हेडर है",
        bulkContentColLabel = "QR सामग्री कॉलम",
        bulkLabelColLabel = "शीर्षक / लेबल कॉलम",
        bulkNoLabelCol = "ऑटो",
        bulkRowsDetectedPrefix = "तैयार:",
        bulkRowsDetectedSuffix = "पंक्तियाँ कतार में (अधिकतम 200)",
        bulkCollectionTitleLabel = "कलेक्शन का नाम (वैकल्पिक)",
        bulkGenerateAllBtn = "सभी QR कोड बनाएं",
        bulkGeneratingProgress = "QR कोड तैयार हो रहे हैं...",
        bulkGeneratedCountSuffix = "QR कोड तैयार",
        bulkSaveAllGalleryBtn = "सभी सहेजें",
        bulkSaveAllHistoryBtn = "इतिहास में सहेजें",
        bulkShareZipBtn = "ZIP शेयर करें",
        bulkClearBtn = "साफ़ करें",
        bulkSavedGalleryPrefix = "गैलरी में सहेजे गए:",
        bulkSavedHistoryToast = "बल्क QR कलेक्शन इतिहास में सहेजा गया!",
        bulkEmptyCsvToast = "कृपया पहले CSV फ़ाइल या मान्य पंक्तियाँ दर्ज करें।",
        bulkCsvLoadErrorToast = "CSV फ़ाइल पढ़ी नहीं जा सकी (अधिकतम 2 MB UTF-8)।",
        bulkFileLoadedToast = "CSV लोड हो गया:",
        bulkDownloadOneDesc = "QR इमेज सहेजें",
        bulkShareOneDesc = "QR इमेज शेयर करें",
        bulkTapToPreviewHint = "बड़ा देखने, सहेजने या शेयर करने के लिए किसी भी QR कार्ड पर टैप करें"
    ),
    history = HistoryStrings(
        cloudSyncTab = "क्लाउड सिंक",
        localStorageTab = "स्थानीय (डिवाइस)",
        searchHistoryHint = "सामग्री, तारीख या प्रकार से खोजें...",
        filterAll = "सारे",
        filterScanned = "स्कैन",
        filterGenerated = "बनाए गए",
        filterPanelLabel = "फ़िल्टर",
        codeTypeFilterLabel = "कोड प्रकार:",
        dateFilterLabel = "तारीख:",
        allTypes = "सभी प्रकार",
        dateAny = "कभी भी",
        dateToday = "आज",
        dateLast7Days = "पिछले 7 दिन",
        dateLast30Days = "पिछले 30 दिन",
        datePickCustom = "तारीख चुनें",
        resetFiltersBtn = "फ़िल्टर हटाएं",
        clearLocalTitle = "स्थानीय इतिहास साफ़ करें?",
        clearLocalDesc = "क्या आप डिवाइस पर सहेजे गए सभी स्थानीय QR कोड हटाना चाहते हैं?",
        yesClear = "हाँ, मिटाएं",
        cancel = "रद्द करें",
        localClearedToast = "स्थानीय इतिहास मिटा दिया गया!",
        noHistoryFound = "कोई इतिहास नहीं मिला",
        noMatchingResults = "कोई मेल खाता परिणाम नहीं",
        emptyHistoryHint = "स्कैन किए गए और बनाए गए QR कोड यहाँ दिखाई देंगे।",
        tryAnotherQuery = "सर्च क्वेरी बदलने का प्रयास करें।",
        badgeGenerated = "बनाया",
        badgeScanned = "स्कैन",
        typePrefix = "प्रकार:",
        datePrefix = "दिनांक:",
        deleteDesc = "हटाएं",
        syncStatusActive = "रियल-टाइम क्लाउड सिंक चालू",
        syncNowBtn = "सिंक करें",
        syncingText = "Firestore में सिंक हो रहा है...",
        allSyncedText = "सभी लोकल स्कैन सुरक्षित हैं",
        localPendingSuffix = "लोकल शेष",
        syncedAcrossDevicesSuffix = "सभी डिवाइस पर सिंक",
        syncedSuccessToast = "क्लाउड सिंक पूरा हुआ!",
        clearCloudTitle = "क्लाउड इतिहास साफ़ करें?",
        clearCloudDesc = "यह आपके खाते से सिंक किए गए सभी QR कोड सभी डिवाइस से स्थायी रूप से हटा देगा।",
        cloudClearedToast = "क्लाउड इतिहास मिटा दिया गया!",
        saveToLocalDesc = "डिवाइस में सहेजें",
        savedLocallyToast = "डिवाइस में सहेजा गया!",
        syncedBadgeDesc = "क्लाउड पर सिंक",
        pendingSyncBadgeDesc = "क्लाउड सिंक बाकी"
    ),
    ai = AiStudioStrings(
        aiSubChat = "चैट + खोज",
        aiSubImage = "इमेज स्टूडियो",
        aiSubVoice = "वॉइस • ऑडियो",
        aiSubSaved = "सहेजे गए",
        clearChatDesc = "चैट साफ़ करें",
        chatPlaceholderNormal = "Gemini से कुछ भी पूछें...",
        chatPlaceholderSearch = "वेब पर ताज़ा जानकारी खोजें...",
        chatPlaceholderMaps = "नज़दीकी स्थान, कैफे या पता खोजें...",
        thinking = "सोच रहा है...",
        sourcesLabel = "स्रोत (Sources):",
        makeQrBtn = "QR बनाएं",
        saveCloudBtn = "सहेजें",
        savedCloudToast = "क्लाउड में सहेजा गया!",
        savedNotesEmpty = "चैट या ट्रांसक्रिप्शन से सहेजे गए AI नोट्स यहाँ दिखाई देंगे।",
        imageStudioTitle = "Gemini Nano Banana 2.1 इमेज स्टूडियो",
        imageStudioSubtitle = "टेक्स्ट प्रॉम्प्ट से नई इमेज बनाएं या चुनी हुई फ़ोटो को AI से संपादित करें।",
        editModeActive = "इमेज संपादन मोड सक्रिय",
        editModeSubtitle = "आपका प्रॉम्प्ट इस इमेज को बदलेगा",
        imagePromptLabel = "इमेज विवरण लिखें...",
        imageEditPromptLabel = "इमेज में क्या बदलाव करना है? लिखें...",
        imagePromptHint = "जैसे: A futuristic neon QR temple in cyber forest, 4k studio lighting",
        pickPhotoBtn = "फ़ोटो चुनें",
        generateImageBtn = "इमेज बनाएं",
        editImageBtn = "इमेज बदलें",
        generatedImagePlaceholder = "जनरेट की गई इमेज यहाँ दिखाई देगी",
        generatingImageProgress = "Gemini इमेज तैयार कर रहा है (30-60 सेकंड लग सकते हैं)...",
        editThisImageBtn = "इसे संपादित करें",
        saveGalleryBtn = "गैलरी में सहेजें",
        liveVoiceTitle = "Gemini Live वॉइस बातचीत",
        liveVoiceSubtitle = "रियल-टाइम में बोलकर Gemini से सीधी बात करें (gemini-3.1-flash-live-preview)",
        tapToStartVoice = "बोलना शुरू करने के लिए टैप करें",
        connectingLive = "Live सत्र से कनेक्ट हो रहा है...",
        liveActiveSpeak = "लाइव बातचीत चालू है — अभी बोलें!",
        audioTranscribeTitle = "ऑडियो ट्रांसक्रिप्शन (Speech to Text)",
        audioTranscribeSubtitle = "माइक्रोफ़ोन से ऑडियो रिकॉर्ड करें और Gemini से सटीक टेक्स्ट व सारांश पाएं।",
        recordAudioBtn = "ऑडियो रिकॉर्ड करें",
        stopAndTranscribeBtn = "रोकें और ट्रांसक्राइब करें",
        transcribingBtn = "ट्रांसक्राइब हो रहा है...",
        recordingActiveHint = "रिकॉर्डिंग चालू है... समाप्त करने के लिए ऊपर टैप करें।",
        transcribingProgress = "Gemini आपके ऑडियो को टेक्स्ट में बदल रहा है...",
        makeTranscriptQrBtn = "ट्रांसक्रिप्ट का QR बनाएं"
    ),
    play = PlayHubStrings(
        playSubGame = "2D गेम",
        playSub3D = "3D दृश्य",
        playSubMaps = "मैप्स खोज",
        scoreLabel = "स्कोर",
        levelLabel = "लेवल",
        bestLabel = "सर्वश्रेष्ठ",
        gamePaused = "खेल रुका हुआ है",
        gameOver = "गेम ओवर!",
        gameTitleDesc = "स्वाइप या D-Pad से हरे QR ब्लॉक इकट्ठा करें। दीवारों और लाल फ़ायरवॉल से बचें!",
        gameOverSaved = "क्लाउड में सहेजा गया!",
        startGameBtn = "खेल शुरू करें",
        resumeGameBtn = "जारी रखें",
        playAgainBtn = "फिर से खेलें",
        cloudTopScores = "क्लाउड टॉप स्कोर",
        noScoresYet = "अभी कोई स्कोर नहीं",
        loading = "लोड हो रहा है...",
        scene3dTitle = "3D QR होलो-क्यूब स्टूडियो",
        scene3dSubtitle = "घुमाने के लिए स्क्रीन पर ड्रैग करें",
        spinChip = "स्पिन",
        wireChip = "वायर",
        zoomLabel = "ज़ूम",
        mapsFinderTitle = "Google Maps स्थान खोजक",
        fetchingLocation = "स्थान प्राप्त किया जा रहा है...",
        grantLocPrompt = "नज़दीकी परिणामों के लिए लोकेशन अनुमति दें",
        allowBtn = "अनुमति",
        mapsSearchHint = "नज़दीकी कैफे, पार्क, स्टेशन खोजें...",
        mapsIdleHint = "इंटरैक्टिव मैप पर स्थान खोजें और किसी भी लोकेशन का QR कोड बनाएं।",
        mapTapToPinHint = "पिन लगाने के लिए मैप पर कहीं भी टैप करें",
        mapDroppedPin = "चुना गया स्थान",
        mapDirectionsBtn = "रास्ता (Maps)",
        mapCreateQrBtn = "लोकेशन QR",
        mapLayerStreets = "सड़कें",
        mapLayerClassic = "OSM",
        mapLayerDark = "डार्क",
        mapNoSearchResults = "कोई स्थान नहीं मिला।",
        mapSearchFailed = "खोज विफल रही। इंटरनेट जांचें।",
        mapCurrentLocation = "मेरा GPS स्थान"
    )
)

fun stringsFor(language: AppLanguage): AppStrings = when (language) {
    AppLanguage.ENGLISH -> EnglishStrings
    AppLanguage.HINDI -> HindiStrings
}

val LocalAppStrings = compositionLocalOf { EnglishStrings }
