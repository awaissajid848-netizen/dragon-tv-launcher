package com.example;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Fast host-side unit tests for Dragon TV Launcher pure Java logic.
 */
public class DragonTvUnitTest {

    @Test
    public void smartTubeOsCompatibilityMatchesApi17Floor() {
        assertFalse(SmartTubeManager.isOsCompatibleWithSmartTube(14));
        assertFalse(SmartTubeManager.isOsCompatibleWithSmartTube(15));
        assertFalse(SmartTubeManager.isOsCompatibleWithSmartTube(16));
        assertTrue(SmartTubeManager.isOsCompatibleWithSmartTube(17));
        assertTrue(SmartTubeManager.isOsCompatibleWithSmartTube(21));
        assertTrue(SmartTubeManager.isOsCompatibleWithSmartTube(36));
    }

    @Test
    public void smartTubeKnownAndCustomPackageMatching() {
        assertTrue(SmartTubeManager.isKnownSmartTubePackage("org.smarttube.stable", ""));
        assertTrue(SmartTubeManager.isKnownSmartTubePackage("org.smarttube.beta", null));
        assertTrue(SmartTubeManager.isKnownSmartTubePackage("com.teamsmart.videomanager.tv", ""));
        assertTrue(SmartTubeManager.isKnownSmartTubePackage("com.custom.tv.youtube", "com.custom.tv.youtube"));
        assertFalse(SmartTubeManager.isKnownSmartTubePackage("com.example.random", ""));
        assertFalse(SmartTubeManager.isKnownSmartTubePackage("", ""));
        assertFalse(SmartTubeManager.isKnownSmartTubePackage(null, "org.smarttube.stable"));
    }

    @Test
    public void displayResolutionTierClassification() {
        assertEquals("4K UHD", TvDisplayManager.classifyResolutionTier(3840, 2160));
        assertEquals("1080p", TvDisplayManager.classifyResolutionTier(1920, 1080));
        assertEquals("720p", TvDisplayManager.classifyResolutionTier(1280, 720));
        assertEquals("480p", TvDisplayManager.classifyResolutionTier(720, 480));
        assertEquals("480p", TvDisplayManager.classifyResolutionTier(854, 480));
        assertEquals("", TvDisplayManager.classifyResolutionTier(320, 240));
    }

    @Test
    public void displayModeLabelFormatting() {
        assertEquals("1080p  (1920 x 1080 @ 60 Hz)", TvDisplayManager.formatModeLabel(1920, 1080, 59.94f));
        assertEquals("720p  (1280 x 720 @ 50 Hz)", TvDisplayManager.formatModeLabel(1280, 720, 50.0f));
        assertEquals("1024 x 600", TvDisplayManager.formatModeLabel(1024, 600, 0f));
    }

    @Test
    public void cleanupProtectsCriticalPackagesAndAllowsUserApps() {
        String self = "com.aistudio.dragontvlauncher.drgtvl";
        String customSmartTube = "org.myfork.smarttube";

        assertTrue(CleanupManager.isProtectedPackage(self, self, customSmartTube));
        assertTrue(CleanupManager.isProtectedPackage(customSmartTube, self, customSmartTube));
        assertTrue(CleanupManager.isProtectedPackage("org.smarttube.stable", self, customSmartTube));
        assertTrue(CleanupManager.isProtectedPackage("android", self, customSmartTube));
        assertTrue(CleanupManager.isProtectedPackage("com.android.settings", self, customSmartTube));
        assertTrue(CleanupManager.isProtectedPackage("com.android.systemui", self, customSmartTube));
        assertTrue(CleanupManager.isProtectedPackage("com.android.packageinstaller", self, customSmartTube));
        assertTrue(CleanupManager.isProtectedPackage("com.android.inputmethod.latin", self, customSmartTube));
        assertTrue(CleanupManager.isProtectedPackage("com.vendor.wifi.service", self, customSmartTube));
        assertTrue(CleanupManager.isProtectedPackage("com.vendor.hdmi.manager", self, customSmartTube));

        assertFalse(CleanupManager.isProtectedPackage("com.example.unusedgame", self, customSmartTube));
        assertFalse(CleanupManager.isProtectedPackage("com.bloat.newsreader", self, customSmartTube));
    }

    @Test
    public void tvSourceInputMatchingCoversHdmiVgaAv() {
        TvSourceManager.SourceDef hdmi2 = TvSourceManager.findSourceById("hdmi2");
        TvSourceManager.SourceDef vga = TvSourceManager.findSourceById("vga");
        TvSourceManager.SourceDef av3 = TvSourceManager.findSourceById("av3");

        assertTrue(TvSourceManager.matchesSourceInputText(hdmi2, "HDMI 2"));
        assertFalse(TvSourceManager.matchesSourceInputText(hdmi2, "HDMI 1"));
        assertTrue(TvSourceManager.matchesSourceInputText(vga, "PC / VGA Input"));
        assertTrue(TvSourceManager.matchesSourceInputText(av3, "Composite AV3"));
        assertEquals(7, TvSourceManager.DEFAULT_SOURCES.length);
    }

    @Test
    public void fileManagerClassificationAndSizeFormatting() {
        assertEquals("APK", FileManagerActivity.classifyFileBadge("smarttube_stable.APK"));
        assertEquals("VIDEO", FileManagerActivity.classifyFileBadge("movie.mkv"));
        assertEquals("AUDIO", FileManagerActivity.classifyFileBadge("song.mp3"));
        assertEquals("IMG", FileManagerActivity.classifyFileBadge("photo.jpg"));
        assertEquals("DOC", FileManagerActivity.classifyFileBadge("notes.txt"));
        assertEquals("FILE", FileManagerActivity.classifyFileBadge("archive.bin"));

        assertEquals("512 B", FileManagerActivity.formatFileSize(512L));
        assertEquals("4 KB", FileManagerActivity.formatFileSize(4096L));
        assertEquals("5 MB", FileManagerActivity.formatFileSize(5L * 1024L * 1024L));
        assertEquals("1.5 GB", FileManagerActivity.formatFileSize(1610612736L));
    }

    @Test
    public void fileProviderRecognizesApkMimeType() {
        assertEquals(
                "application/vnd.android.package-archive",
                DragonFileProvider.guessMimeType("DragonTV.apk"));
    }
}
