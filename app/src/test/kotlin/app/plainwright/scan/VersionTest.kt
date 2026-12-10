package app.plainwright.scan

import org.junit.Assert.assertTrue
import org.junit.Test

class VersionTest {
    /** Versions must look like major.minor.patch, matching CHANGELOG.md. */
    @Test fun versionNameIsSemantic() {
        assertTrue(Regex("""\d+\.\d+\.\d+""").matches(BuildConfig.VERSION_NAME))
    }
}
