from pathlib import Path
import sys
import unittest

sys.path.insert(0, str(Path(__file__).resolve().parent))
import release


GRADLE = '''
    defaultConfig {
        minSdk = 29
        versionCode = 55
        versionName = "0.1.54"
    }
'''


class ReleaseTest(unittest.TestCase):
    def test_bump_moves_name_and_code_together(self):
        text, code = release.bump(GRADLE, "0.1.55")
        self.assertEqual(code, 56)
        self.assertEqual(release.read_version(text), ("0.1.55", 56))
        self.assertIn("minSdk = 29", text)

    def test_bump_refuses_versions_that_are_not_newer_or_malformed(self):
        for bad in ("0.1.54", "0.1.9", "0.2", "v0.1.55", "0.1.55-beta"):
            with self.assertRaises(release.ReleaseError, msg=bad):
                release.bump(GRADLE, bad)
        self.assertEqual(release.bump(GRADLE, "0.2.0")[1], 56)

    def test_next_version_increments_patch_numerically(self):
        self.assertEqual(release.next_version("0.1.54"), "0.1.55")
        self.assertEqual(release.next_version("1.2.9"), "1.2.10")
        self.assertEqual(release.next_version("2.0.0-nosih"), "2.0.1-nosih")

    def test_bump_handles_suffixed_current_version(self):
        nosih_gradle = GRADLE.replace('versionName = "0.1.54"', 'versionName = "2.0.0-nosih"')
        text, code = release.bump(nosih_gradle, "2.0.1")
        self.assertEqual(code, 56)
        self.assertEqual(release.read_version(text), ("2.0.1", 56))

    def test_parse_badging_and_certs(self):
        badging = "package: name='com.nosih.ai' versionCode='56' versionName='0.1.55' platformBuildVersionName='16'"
        self.assertEqual(release.parse_badging(badging), {"package": "com.nosih.ai", "code": 56, "name": "0.1.55"})
        certs = "Signer #1 certificate DN: CN=Mika\nSigner #1 certificate SHA-256 digest: " + "a" * 64 + "\n"
        self.assertEqual(release.parse_certs(certs), ["a" * 64])

    def test_read_properties_skips_comments_and_keeps_equals_in_values(self):
        props = release.read_properties("# c\n\nmikaReleaseStorePassword=ab=c\nsdk.dir = /sdk\n")
        self.assertEqual(props, {"mikaReleaseStorePassword": "ab=c", "sdk.dir": "/sdk"})

    def test_apk_names_match_the_published_assets(self):
        self.assertEqual(release.apk_names("0.1.55"), ["Mika-v0.1.55.apk", "Mika-v0.1.55-arm64.apk"])


if __name__ == "__main__":
    unittest.main()
