
import importlib.util
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

SOURCE = Path(__file__).with_name("maqis.py")

SPEC = importlib.util.spec_from_file_location("maqis", SOURCE)
maqis = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(maqis)


class MAQISTests(unittest.TestCase):

    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.root = Path(self.temp.name)
        self.results = maqis.results
        self.results.clear()

        self.root_patch = patch.object(maqis, "ROOT", self.root)
        self.root_patch.start()

    def tearDown(self):
        self.root_patch.stop()
        self.results.clear()
        self.temp.cleanup()

    def write(self, relative, content):
        path = self.root / relative
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(content, encoding="utf-8")
        return path

    def statuses(self):
        return [item["status"] for item in self.results]

    def test_missing_required_file_is_detected(self):
        maqis.check_required_files()

        self.assertEqual(self.results[0]["status"], "FAIL")
        self.assertIn(
            "app/build.gradle",
            self.results[0]["evidence"]
        )

    def test_stale_context_sha_is_warning(self):
        self.write(
            "MONOLITH_CONTEXT.md",
            "### Build workflow\n\n"
            "Latest inspected file SHA:\n"
            "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\n"
        )

        workflow = self.write(
            ".github/workflows/build.yml",
            "name: test\n"
        )

        with patch.object(
            maqis,
            "git_blob_sha",
            return_value="bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"
        ):
            maqis.check_context_sha()
        self.assertEqual(self.results[0]["status"], "WARN")
        self.assertEqual(
            self.results[0]["message"],
            "Context workflow SHA is stale."
        )
        self.assertIn(
            "Recorded: aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
            self.results[0]["evidence"]
        )
        self.assertIn(
            "Actual: bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb",
            self.results[0]["evidence"]
        )

    def test_valid_manifest_passes_launcher_checks(self):
        self.write(
            "app/src/main/AndroidManifest.xml",
            """<manifest xmlns:android="http://schemas.android.com/apk/res/android">
                <application>
                    <activity
                        android:name=".SplashActivity"
                        android:exported="true">
                        <intent-filter>
                            <action android:name="android.intent.action.MAIN"/>
                            <category android:name="android.intent.category.LAUNCHER"/>
                        </intent-filter>
                    </activity>
                </application>
            </manifest>"""
        )

        maqis.check_manifest()

        self.assertIn("PASS", self.statuses())
        self.assertNotIn("FAIL", self.statuses())

    def test_missing_launcher_is_detected(self):
        self.write(
            "app/src/main/AndroidManifest.xml",
            """<manifest xmlns:android="http://schemas.android.com/apk/res/android">
                <application>
                    <activity android:name=".MainActivity"
                              android:exported="false"/>
                </application>
            </manifest>"""
        )

        maqis.check_manifest()

        self.assertIn("FAIL", self.statuses())

    def test_wrong_exported_value_is_detected(self):
        self.write(
            "app/src/main/AndroidManifest.xml",
            """<manifest xmlns:android="http://schemas.android.com/apk/res/android">
                <application>
                    <activity android:name=".SplashActivity"
                              android:exported="false">
                        <intent-filter>
                            <action android:name="android.intent.action.MAIN"/>
                            <category android:name="android.intent.category.LAUNCHER"/>
                        </intent-filter>
                    </activity>
                </application>
            </manifest>"""
        )

        maqis.check_manifest()

        self.assertIn("FAIL", self.statuses())

    def test_namespace_difference_is_not_a_failure(self):
        self.write(
            "app/build.gradle",
            """android {
                namespace 'com.monolith.internal'
                defaultConfig {
                    applicationId "com.monolith"
                }
            }"""
        )

        maqis.check_gradle_identity()

        self.assertNotIn("FAIL", self.statuses())
        self.assertNotIn("WARN", self.statuses())

    def test_report_contains_machine_readable_results(self):
        maqis.record(
            "MAQIS-TEST",
            "PASS",
            "Test report"
        )

        with patch.object(
            maqis,
            "REPORT_DIR",
            self.root / "reports"
        ):
            maqis.write_reports()

        import json

        report = self.root / "reports" / "report.json"
        self.assertTrue(report.is_file())

        data = json.loads(report.read_text(encoding="utf-8"))
        self.assertEqual(data["counts"]["PASS"], 1)


    def test_release_allocator_rejects_legacy_version_files(self):
        self.write("VERSION", "legacy\\n")
        self.write("app/build.gradle", "android {}")
        self.write(".github/workflows/build.yml", "name: test")
        self.write(".github/scripts/android-validation.sh", "set -e")
        maqis.check_release_version_architecture()
        self.assertEqual(self.results[0]["status"], "FAIL")
        self.assertIn("VERSION", self.results[0]["evidence"][0])

    def test_direct_run_number_identity_accepts_artifact_only_architecture(self):
        self.write(
            "app/build.gradle",
            'applicationId "com.monolith" MONOLITH_VERSION_CODE '
            'MONOLITH_VERSION_NAME MONOLITH_RELEASE_SIGNING_CONFIGURATION_MISSING '
            'MONOLITH_RELEASE_KEYSTORE_FILE_NOT_FOUND '
            'signingConfig signingConfigs.release'
        )
        self.write(
            ".github/workflows/build.yml",
            'VERSION_CODE="${GITHUB_RUN_NUMBER:?GITHUB_RUN_NUMBER is required for production builds}" '
            'VERSION_NAME="MONOLITH-$VERSION_CODE" '
            'c46d266242d68dc12282d05f0d5242291b809e2a997d3507665926348fbb9cf6 '
            '# Match the historical artifact contract: preserve every APK that was actually produced. '
            'if [ -s "$APK_PATH" ]; then '
            'if [ -n "${VALIDATED_APK_SHA256:-}" ]; then '
            'APK_STRUCTURALLY_VALIDATED=true '
            'APK_STRUCTURAL_VALIDATION=PASS APK_STRUCTURAL_VALIDATION=NOT_CONFIRMED '
            'if [ "$APK_STRUCTURALLY_VALIDATED" != "true" ]; then '
            'sha256sum "$APK_FILE_NAME" > SHA256SUMS.txt '
            'APK_CHANGED_AFTER_STRUCTURAL_VALIDATION PACKAGED_APK_CHECKSUM_MANIFEST_FAILED '
            'if [ "$RELEASE_READY" = "true" ]; then DISTRIBUTABLE_APK=NO '
            'actions: read '
        )
        self.write(
            ".github/scripts/android-validation.sh",
            "# Mandatory production upgrade validation: no workflow flag may skip this gate. gh run download repos/$GITHUB_REPOSITORY/actions/runs/$run_id/artifacts"
        )
        maqis.check_release_version_architecture()
        self.assertEqual(self.results[0]["status"], "PASS")

    def test_release_architecture_rejects_temporary_signing_and_predecessor_fallback(self):
        self.write("app/build.gradle", "dummy.keystore")
        self.write(".github/workflows/build.yml", "openssl rand MONOLITH Temporary CI")
        self.write(".github/scripts/android-validation.sh", "gh run download previous-main-runs.tsv")
        maqis.check_release_version_architecture()
        self.assertEqual(self.results[0]["status"], "FAIL")
        evidence = " ".join(self.results[0]["evidence"])
        self.assertIn("dummy signing keystore fallback", evidence)
        self.assertIn("previous-run APK fallback", evidence)



if __name__ == "__main__":
    unittest.main(verbosity=2)
