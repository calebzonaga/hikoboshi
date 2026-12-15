#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
OUT=$(mktemp -d); trap 'rm -rf "$OUT"' EXIT
javac -encoding UTF-8 -d "$OUT" \
  app/src/main/java/dev/kotoba/launcher/{WorldClockMap,DictionarySpelling,DailyWordIndex,HomeWindowLayout,MinuteTickPolicy,ConnectionIndicatorRefresh,DefaultNetworkState,CatalogScanGate,DrawerCatalogProjection,HorizontalDrawerSelection,BackupJsonDepth,CatalogLocaleResources,ClockGlyphLayout,ClockPulseDeadline,ExactAppSearchIndex,FirstOpenSetup,IdleWorker,DictionaryWarmLease,UpdatePolicy,ActionFeedback,AmbientCadence,AppearanceMode,AppDrawerIndex,AppEditDefaults,AppIconPalette,AppInitial,AppNames,AppReadingEdit,AppSearchOrder,BatteryDisplayScale,BatteryChargeBadge,StatusIndicatorPlacement,CalendarText,ClockColonPulse,ClockReading,CrtFilterStyle,DailyWordRotation,DayPart,DrawerFacePool,DrawerRowStyle,DrawerViewport,EqualizerMotion,EnglishGuide,ExamineHoldTiming,FavoriteCrtTiming,FavoriteGridLayout,FavoriteListLayout,FavoriteReorder,FavoriteSlots,FavoriteUndo,GameKanjiIcons,GreetingEnglish,GreetingLines,GreetingTickerMotion,HapticPattern,HomeKanjiGlow,HomePinPolicy,HomeQuickActions,HomeWeather,KanaJump,KanaPreviewPosition,LauncherRefreshRate,Lexicon,LibraryTextPages,MainPageSwipe,MainSectionScrollMemory,MediaDockStatus,MediaTimeline,MemoFeedOrder,MenuOptionGlossary,NightPalette,PixelCoverSize,PixelShellGeometry,PracticeFlame,ReadingText,ReaderContext,RenshuuContract,ReleaseNotes,SavedWordIndex,SearchGestureTip,SerialStory,SettingsCaption,SettingsSearchTarget,SharedReaderInput,StudyMenu,ThemePalette,WifiBadgeSignal}.java \
  tests/{WorldClockMapTest,DictionarySpellingTest,DailyWordIndexTest,HomeWindowLayoutTest,MinuteTickPolicyTest,ConnectionIndicatorRefreshTest,DefaultNetworkStateTest,CatalogScanGateTest,DrawerCatalogProjectionTest,HorizontalDrawerSelectionTest,BackupJsonDepthTest,CatalogLocaleResourcesTest,ClockDrawWorkTest,ExactAppSearchIndexTest,FirstOpenSetupTest,IdleWorkerTest,DictionaryWarmLeaseTest,UpdatePolicyTest,ActionFeedbackTest,AmbientCadenceTest,AppearanceModeTest,BatteryDisplayScaleTest,BatteryChargeBadgeTest,StatusIndicatorPlacementTest,ClockColonPulseTest,ClockReadingTest,CrtFilterStyleTest,DailyWordRotationTest,DayPartTest,DrawerFacePoolTest,DrawerRowStyleTest,DrawerViewportTest,EqualizerMotionTest,EnglishGuideTest,ExamineHoldTimingTest,FavoriteCrtTimingTest,FavoriteGridLayoutTest,FavoriteListLayoutTest,FavoriteReorderTest,FavoriteSlotsTest,FavoriteUndoTest,GameKanjiIconsTest,KotobaTest,AppNamesRegression,AppReadingEditTest,AppSearchOrderTest,AppIconPaletteTest,GreetingEnglishTest,GreetingTickerMotionTest,HapticPatternTest,HomeKanjiGlowTest,HomePinPolicyTest,HomeQuickActionsTest,HomeWeatherTest,KanaPreviewPositionTest,LauncherRefreshRateTest,AppDrawerIndexTest,AppEditDefaultsTest,LibraryTextPagesTest,MainPageSwipeTest,MainSectionScrollMemoryTest,MediaDockStatusTest,MediaTimelineTest,MemoFeedOrderTest,MenuOptionGlossaryTest,PixelCoverSizeTest,PixelShellGeometryTest,PracticeFlameTest,ReaderContextTest,RenshuuContractTest,ReleaseNotesTest,SavedWordIndexTest,SearchGestureTipTest,SerialStoryTest,SettingsCaptionTest,SettingsSearchTargetTest,SharedReaderInputTest,StudyMenuTest,WifiBadgeSignalTest}.java
for suite in WorldClockMapTest DictionarySpellingTest DailyWordIndexTest HomeWindowLayoutTest MinuteTickPolicyTest ConnectionIndicatorRefreshTest DefaultNetworkStateTest CatalogScanGateTest DrawerCatalogProjectionTest HorizontalDrawerSelectionTest BackupJsonDepthTest CatalogLocaleResourcesTest ClockDrawWorkTest ExactAppSearchIndexTest FirstOpenSetupTest IdleWorkerTest DictionaryWarmLeaseTest UpdatePolicyTest ActionFeedbackTest AmbientCadenceTest AppearanceModeTest BatteryDisplayScaleTest BatteryChargeBadgeTest StatusIndicatorPlacementTest ClockColonPulseTest ClockReadingTest CrtFilterStyleTest DailyWordRotationTest DayPartTest DrawerFacePoolTest DrawerRowStyleTest DrawerViewportTest EqualizerMotionTest EnglishGuideTest ExamineHoldTimingTest FavoriteCrtTimingTest FavoriteGridLayoutTest FavoriteListLayoutTest FavoriteReorderTest FavoriteSlotsTest FavoriteUndoTest GameKanjiIconsTest KotobaTest AppNamesRegression AppReadingEditTest AppSearchOrderTest AppIconPaletteTest GreetingEnglishTest GreetingTickerMotionTest HapticPatternTest HomeKanjiGlowTest HomePinPolicyTest HomeQuickActionsTest HomeWeatherTest KanaPreviewPositionTest LauncherRefreshRateTest AppDrawerIndexTest AppEditDefaultsTest LibraryTextPagesTest MainPageSwipeTest MainSectionScrollMemoryTest MediaDockStatusTest MediaTimelineTest MemoFeedOrderTest MenuOptionGlossaryTest PixelCoverSizeTest PixelShellGeometryTest PracticeFlameTest ReaderContextTest RenshuuContractTest ReleaseNotesTest SavedWordIndexTest SearchGestureTipTest SerialStoryTest SettingsCaptionTest SettingsSearchTargetTest SharedReaderInputTest StudyMenuTest WifiBadgeSignalTest; do
  java -cp "$OUT" "dev.kotoba.launcher.$suite"
done

# Player sheet travel is independent of layout sizing and physical orientation.
javac -encoding UTF-8 -cp "$OUT" -d "$OUT" \
  app/src/main/java/dev/kotoba/launcher/BetaPlayerSheetMotion.java tests/BetaPlayerSheetMotionTest.java
java -cp "$OUT" dev.kotoba.launcher.BetaPlayerSheetMotionTest

javac -encoding UTF-8 -cp "$OUT" -d "$OUT" \
  app/src/main/java/dev/kotoba/launcher/BetaPlayerLayout.java tests/BetaPlayerLayoutTest.java
java -cp "$OUT" dev.kotoba.launcher.BetaPlayerLayoutTest

javac -encoding UTF-8 -cp "$OUT" -d "$OUT" \
  app/src/main/java/dev/kotoba/launcher/BetaAlbumAspect.java tests/BetaAlbumAspectTest.java
java -cp "$OUT" dev.kotoba.launcher.BetaAlbumAspectTest

javac -encoding UTF-8 -cp "$OUT" -d "$OUT" \
  app/src/main/java/dev/kotoba/launcher/PlayerPixelIcon.java tests/PlayerPixelIconTest.java
java -cp "$OUT" dev.kotoba.launcher.PlayerPixelIconTest

javac -encoding UTF-8 -cp "$OUT" -d "$OUT" \
  app/src/main/java/dev/kotoba/launcher/PixelSeekRail.java tests/PixelSeekRailTest.java
java -cp "$OUT" dev.kotoba.launcher.PixelSeekRailTest

javac -encoding UTF-8 -cp "$OUT" -d "$OUT" \
  app/src/main/java/dev/kotoba/launcher/FavoriteGridSlots.java tests/FavoriteGridSlotsTest.java
java -cp "$OUT" dev.kotoba.launcher.FavoriteGridSlotsTest

javac -encoding UTF-8 -cp "$OUT" -d "$OUT" \
  app/src/main/java/dev/kotoba/launcher/ShortcutLandscapeLayout.java tests/ShortcutLandscapeLayoutTest.java
java -cp "$OUT" dev.kotoba.launcher.ShortcutLandscapeLayoutTest

javac -encoding UTF-8 -cp "$OUT" -d "$OUT" \
  app/src/main/java/dev/kotoba/launcher/JishoDesk.java tests/JishoDeskTest.java
java -cp "$OUT" dev.kotoba.launcher.JishoDeskTest

javac -encoding UTF-8 -cp "$OUT" -d "$OUT" \
  app/src/main/java/dev/kotoba/launcher/AppRailSelection.java tests/AppRailSelectionTest.java
java -cp "$OUT" dev.kotoba.launcher.AppRailSelectionTest

# Exercise real private-cache files with a fake archive parser on the host.
javac -encoding UTF-8 -cp "$OUT" -d "$OUT" \
  app/src/main/java/dev/kotoba/launcher/UpdateCache.java tests/UpdateCacheTest.java
java -cp "$OUT" dev.kotoba.launcher.UpdateCacheTest

javac -encoding UTF-8 -cp "$OUT" -d "$OUT" \
  app/src/main/java/dev/kotoba/launcher/{TrainMotionClock,TrainTapGesture,TrainSpeedAction,TrainExpressStreaks,TrainCloudMotion}.java \
  tests/TrainExpressTest.java
java -cp "$OUT" dev.kotoba.launcher.TrainExpressTest

javac -encoding UTF-8 -cp "$OUT" -d "$OUT" \
  app/src/main/java/dev/kotoba/launcher/{TrainRoster,TrainStaticArt,TrainStationMotion,TrainPixelSprites,TrainFleetPixels,TrainFleetHighSpeed,TrainFleetUrban,TrainFleetClassic,TrainFleetSpecial}.java \
  tests/TrainStationTest.java
java -cp "$OUT" dev.kotoba.launcher.TrainStationTest

javac -encoding UTF-8 -cp "$OUT" -d "$OUT" \
  app/src/main/java/dev/kotoba/launcher/TrainPixelSprites.java tests/TrainPixelSpritesTest.java
java -cp "$OUT" dev.kotoba.launcher.TrainPixelSpritesTest

python3 tests/verify-daily-word.py

javac -encoding UTF-8 -cp "$OUT" -d "$OUT" \
  app/src/main/java/dev/kotoba/launcher/DictionaryAssetInstall.java tests/DictionaryAssetInstallTest.java
java -cp "$OUT" dev.kotoba.launcher.DictionaryAssetInstallTest

python3 tests/verify-dictionary-spelling.py "$OUT"

javac -encoding UTF-8 -cp "$OUT" -d "$OUT" \
  app/src/main/java/dev/kotoba/launcher/MemoTimelineData.java tests/MemoTimelineDataTest.java
java -cp "$OUT" dev.kotoba.launcher.MemoTimelineDataTest

javac -encoding UTF-8 -cp "$OUT" -d "$OUT" \
  app/src/main/java/dev/kotoba/launcher/{EpubParser,EpubLibraryData}.java tests/EpubLibraryTest.java
java -cp "$OUT" dev.kotoba.launcher.EpubLibraryTest

javac -encoding UTF-8 -cp "$OUT" -d "$OUT" \
  app/src/main/java/dev/kotoba/launcher/ConfigurationRenderPolicy.java tests/ConfigurationRenderPolicyTest.java
java -cp "$OUT" dev.kotoba.launcher.ConfigurationRenderPolicyTest

javac -encoding UTF-8 -cp "$OUT" -d "$OUT" \
  app/src/main/java/dev/kotoba/launcher/UiSoundLane.java tests/UiSoundLaneTest.java
java -cp "$OUT" dev.kotoba.launcher.UiSoundLaneTest

javac -encoding UTF-8 -cp "$OUT" -d "$OUT" \
  app/src/main/java/dev/kotoba/launcher/PlaybackWaveSamples.java tests/PlaybackWaveSamplesTest.java
java -cp "$OUT" dev.kotoba.launcher.PlaybackWaveSamplesTest

javac -encoding UTF-8 -cp "$OUT" -d "$OUT" \
  app/src/main/java/dev/kotoba/launcher/LivePcmScope.java tests/LivePcmScopeTest.java
java -cp "$OUT" dev.kotoba.launcher.LivePcmScopeTest

javac -encoding UTF-8 -cp "$OUT" -d "$OUT" \
  app/src/main/java/dev/kotoba/launcher/EmbeddedMp3Cover.java tests/EmbeddedMp3CoverTest.java
java -cp "$OUT" dev.kotoba.launcher.EmbeddedMp3CoverTest

javac -encoding UTF-8 -cp "$OUT" -d "$OUT" \
  app/src/main/java/dev/kotoba/launcher/BackupPreviewGate.java tests/BackupPreviewGateTest.java
java -cp "$OUT" dev.kotoba.launcher.BackupPreviewGateTest

javac -encoding UTF-8 -cp "$OUT" -d "$OUT" \
  app/src/main/java/dev/kotoba/launcher/VerifiedUpdateTicket.java tests/VerifiedUpdateTicketTest.java
java -cp "$OUT" dev.kotoba.launcher.VerifiedUpdateTicketTest

javac -encoding UTF-8 -cp "$OUT" -d "$OUT" \
  app/src/main/java/dev/kotoba/launcher/{KanaFlick,KanaFlickMotion}.java tests/KanaFlickMotionTest.java
java -cp "$OUT" dev.kotoba.launcher.KanaFlickMotionTest
javac -encoding UTF-8 -cp "$OUT" -d "$OUT" \
  app/src/main/java/dev/kotoba/launcher/{KanaConversion,EnglishT9}.java \
  tests/{KanaConversionTest,KanaFlickTest}.java \
  app/src/test/java/dev/kotoba/launcher/EnglishT9Test.java
for suite in KanaConversionTest KanaFlickTest EnglishT9Test; do
  java -cp "$OUT" "dev.kotoba.launcher.$suite"
done

javac -encoding UTF-8 -cp "$OUT" -d "$OUT" \
  app/src/main/java/dev/kotoba/launcher/LauncherKeyEdit.java tests/LauncherKeyEditTest.java
java -cp "$OUT" dev.kotoba.launcher.LauncherKeyEditTest

javac -encoding UTF-8 -cp "$OUT" -d "$OUT" \
  app/src/main/java/dev/kotoba/launcher/KanaComposition.java tests/KanaCompositionTest.java
java -cp "$OUT" dev.kotoba.launcher.KanaCompositionTest

javac -encoding UTF-8 -cp "$OUT" -d "$OUT" \
  app/src/main/java/dev/kotoba/launcher/LocalKeyEditObserver.java \
  tests/{KanaLocalEditTest,LocalKeyEditObserverTest}.java
for suite in KanaLocalEditTest LocalKeyEditObserverTest; do
  java -cp "$OUT" "dev.kotoba.launcher.$suite"
done

javac -encoding UTF-8 -cp "$OUT" -d "$OUT" \
  app/src/main/java/dev/kotoba/launcher/EnglishKeySequence.java tests/EnglishKeySequenceTest.java
java -cp "$OUT" dev.kotoba.launcher.EnglishKeySequenceTest

javac -encoding UTF-8 -cp "$OUT" -d "$OUT" \
  app/src/test/java/dev/kotoba/launcher/ReleaseNotesHistoryTest.java \
  tests/EnglishT9CorpusTest.java
java -cp "$OUT" dev.kotoba.launcher.ReleaseNotesHistoryTest
java -cp "$OUT" dev.kotoba.launcher.EnglishT9CorpusTest app/src/main/assets/english-t9.txt

javac -encoding UTF-8 -cp "$OUT" -d "$OUT" \
  app/src/main/java/dev/kotoba/launcher/PlayerVolumeKeys.java tests/PlayerVolumeKeysTest.java
java -cp "$OUT" dev.kotoba.launcher.PlayerVolumeKeysTest

python3 tests/verify-pocket-camera-manifest.py

javac -encoding UTF-8 -cp "$OUT" -d "$OUT" \
  app/src/main/java/dev/kotoba/launcher/PocketPhotoJpeg.java tests/PocketPhotoJpegTest.java
java -cp "$OUT" dev.kotoba.launcher.PocketPhotoJpegTest
javac -encoding UTF-8 -d "$OUT" \
  app/src/main/java/dev/kotoba/launcher/Mp3Playlists.java \
  app/src/test/java/dev/kotoba/launcher/Mp3PlaylistsTest.java
java -cp "$OUT" dev.kotoba.launcher.Mp3PlaylistsTest
echo "MP3 playlists: stable IDs, edit/reload order, removal fallback and limits passed."
javac -encoding UTF-8 -d "$OUT" \
  app/src/main/java/dev/kotoba/launcher/BetaScanConsent.java tests/BetaScanConsentTest.java
java -cp "$OUT" dev.kotoba.launcher.BetaScanConsentTest
echo "MP3 device scan: one explicit consent owner; stale, denied and revoked results fenced."
