name: R8 Evidence (manual, no publish)

on:
  workflow_dispatch:

permissions:
  contents: read

concurrency:
  group: r8-evidence-${{ github.ref }}
  cancel-in-progress: false

jobs:
  r8-evidence:
    name: Collect R8 evidence and build
    runs-on: ubuntu-latest
    timeout-minutes: 60

    steps:
      - name: Checkout exact source revision
        uses: actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1 # v7.0.1
        with:
          ref: ${{ github.sha }}
          fetch-depth: 1
          persist-credentials: false

      - name: Set up JDK 17
        uses: actions/setup-java@77dd5b2ce225ea11469928ac317850245a74ae78 # v6.2.0
        with:
          distribution: temurin
          java-version: '17'

      - name: Set up Android SDK
        uses: android-actions/setup-android@be39fa834029ff78f1a44aa3bb0819b8fc2bd8fd # v4.0.4
        with:
          packages: platform-tools
          log-accepted-android-sdk-licenses: false

      - name: Install pinned Android native toolchain
        shell: bash
        run: |
          set -euo pipefail

          sdkmanager --install \
            "ndk;27.3.13750724" \
            "cmake;3.22.1"

          echo "ANDROID_NDK=$ANDROID_SDK_ROOT/ndk/27.3.13750724" >> "$GITHUB_ENV"
          echo "ANDROID_NDK_HOME=$ANDROID_SDK_ROOT/ndk/27.3.13750724" >> "$GITHUB_ENV"

      - name: Set up project-compatible Gradle
        uses: gradle/actions/setup-gradle@8da46b539cd8fe6ab27ca75128919a18d757604c # v6.4.1
        with:
          gradle-version: '8.0.2'
          cache-cleanup: on-success

      - name: Run R8 evidence script
        shell: bash
        run: |
          bash "$GITHUB_WORKSPACE/.github/scripts/r8-evidence.sh"

      - name: Upload R8 evidence
        if: always()
        uses: actions/upload-artifact@cf430e030ddbb5b0abf93d22962f4752f3646cd9 # v7.0.2
        with:
          name: r8-evidence-${{ github.run_id }}-${{ github.run_attempt }}
          path: r8-evidence/
          if-no-files-found: warn
          retention-days: 14
