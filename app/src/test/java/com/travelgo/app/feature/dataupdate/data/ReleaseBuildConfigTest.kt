package com.travelgo.app.feature.dataupdate.data

import com.travelgo.app.BuildConfig
import com.travelgo.app.core.model.normalizeServerBaseUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ReleaseBuildConfigTest {

    @Test
    fun buildConfigVersionFollowsSemVerAndPositiveCode() {
        assertTrue(
            "BuildConfig.VERSION_CODE must be positive, got ${BuildConfig.VERSION_CODE}",
            BuildConfig.VERSION_CODE > 0
        )
        assertTrue(
            "BuildConfig.VERSION_NAME must follow SemVer X.Y.Z, got '${BuildConfig.VERSION_NAME}'",
            SEMVER_REGEX.matches(BuildConfig.VERSION_NAME)
        )
    }

    @Test
    fun buildConfigApiBaseUrlIsNormalizedAndValidForBuildType() {
        val baseUrl = BuildConfig.API_BASE_URL
        assertTrue("BuildConfig.API_BASE_URL must not be blank", baseUrl.isNotBlank())
        assertFalse("BuildConfig.API_BASE_URL must not end with '/'", baseUrl.endsWith("/"))
        assertEquals(
            baseUrl,
            normalizeServerBaseUrl(baseUrl, allowCleartext = BuildConfig.DEBUG)
        )
        if (!BuildConfig.DEBUG) {
            assertTrue(
                "Release BuildConfig.API_BASE_URL must use HTTPS, got '$baseUrl'",
                baseUrl.startsWith("https://")
            )
        }
        assertEquals(
            "defaultClient().followSslRedirects must match BuildConfig.DEBUG to block HTTPS->HTTP downgrades in Release",
            BuildConfig.DEBUG,
            HttpDataUpdateRemoteSource.defaultClient().followSslRedirects
        )
    }

    @Test
    fun releaseModeResolvesHttpsMetadataAndAbsoluteGitHubReleasesZipUrls() {
        val latestUrl = HttpDataUpdateRemoteSource.resolveRequestUrl(
            baseUrl = "https://data.example.com/",
            rawPathOrUrl = HttpDataUpdateRemoteSource.LATEST_RELEASE_PATH,
            allowCleartext = false
        )
        assertEquals("https://data.example.com/api/releases/latest", latestUrl)

        val datasetZipUrl =
            "https://github.com/phantatdung233/TravelGo/releases/download/dataset-v1.0.0/baseline-1.0.0.zip"
        val resolvedZipUrl = HttpDataUpdateRemoteSource.resolveRequestUrl(
            baseUrl = "https://data.example.com",
            rawPathOrUrl = datasetZipUrl,
            allowCleartext = false
        )
        assertEquals(datasetZipUrl, resolvedZipUrl)

        try {
            HttpDataUpdateRemoteSource.resolveRequestUrl(
                baseUrl = "http://data.example.com",
                rawPathOrUrl = HttpDataUpdateRemoteSource.LATEST_RELEASE_PATH,
                allowCleartext = false
            )
            fail("Expected release mode to reject cleartext HTTP base URL")
        } catch (_: IllegalArgumentException) {
            // Expected
        }

        try {
            HttpDataUpdateRemoteSource.resolveRequestUrl(
                baseUrl = "https://data.example.com",
                rawPathOrUrl = "http://github.com/phantatdung233/TravelGo/releases/download/dataset-v1.0.0/baseline-1.0.0.zip",
                allowCleartext = false
            )
            fail("Expected release mode to reject cleartext HTTP package URL")
        } catch (_: IllegalArgumentException) {
            // Expected
        }
    }

    private companion object {
        val SEMVER_REGEX = Regex("""^\d+\.\d+\.\d+(?:-[0-9A-Za-z.-]+)?$""")
    }
}
