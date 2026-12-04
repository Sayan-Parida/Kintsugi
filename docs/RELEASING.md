# Manual v0.2.0-alpha publication

**Preparation only. Do not execute the tag/publication steps until the operator
explicitly approves publication.** Nothing here relies on GitHub Actions.
v0.2.0-alpha is the first public prerelease; 0.1.0-alpha was a private development
label, not a previously published release.

## Select the exact preparation commit

Use the full preparation SHA linked in the release-preparation completion report.
Alternatively, after fetching main, locate the uniquely named preparation commit:

    git fetch origin main
    release_commit=$(git log -1 --format=%H --grep='^chore: prepare v0.2.0-alpha release$' origin/main)
    test -n "$release_commit"
    git show --no-patch --format=fuller "$release_commit"
    git status --porcelain

Review the SHA against the completion report. Require a clean working tree.
Do not build/tag a later main HEAD merely because it is newer. In a separate
clean checkout, detach at the reviewed SHA:

    git switch --detach "$release_commit"
    export JAVA_HOME=/absolute/path/to/jdk-21
    sh ./mvnw -B --no-transfer-progress verify
    sh distribution/package.sh
    sh testing/distribution_smoke.sh
    sh testing/onboarding_smoke.sh
    PYTHONDONTWRITEBYTECODE=1 python3 testing/release_contents.py
    PYTHONDONTWRITEBYTECODE=1 python3 -m unittest discover -s testing -p 'test_*.py' -v
    (cd target/dist && sha256sum -c SHA256SUMS)

The wrapper downloads Maven 3.10.2 ZIP and validates the repository-pinned SHA-256
before extraction. Without unzip it uses the existing JDK jar tool on those
same bytes. Do not remove the checksum or substitute a different format.
An existing Maven cache is trusted local state, not rehashed at every invocation.
The offline regression is available with the independently verified original ZIP:

    sh testing/wrapper_smoke.sh /absolute/path/to/apache-maven-3.10.2-bin.zip

It exercises a fresh private cache without unzip and rejects wrong checksums and
tampered bytes before extraction. The test substitutes only the transfer with a
local copy; it runs real SHA-256, JDK extraction and Maven --version.

Use the prepared artifact set as a unit, or rebuild and reverify the entire set.
Build/archive bytes may change on another run because no bit-for-bit reproducible
build claim is made. Do not mix a regenerated asset with an earlier SHA256SUMS.
The completed local preparation's sizes/checksums appear in its final report;
newly rebuilt bytes must get their own verified checksum manifest.

## Review exactly four upload assets

    target/dist/kintsugi-0.2.0-alpha-linux.tar.gz
    target/dist/kintsugi-0.2.0-alpha.jar
    target/dist/RELEASE-NOTES.md
    target/dist/SHA256SUMS

Do not upload target wholesale, Maven caches, test reports, fixture JARs, private
profiles, raw attestations, enrollment, keys, policies, lab logs, older alpha
artifacts or the private release-validation directory.

The tar bundle contains only the CLI JAR, installer/launcher/remover, quickstart,
release notes, changelog, deliberately invalid profile example and license notices.
It has no signing material, enrollment or trusted measurement values.
GitHub's automatically generated source archive is separate from these four assets.
The source repository retains required validation tooling and sanitized historical
results; those are not raw evidence.

## Create the tag — after explicit approval only

Verify the reviewed SHA and that the tag does not already exist:

    git rev-parse "$release_commit"
    test -z "$(git ls-remote --tags origin refs/tags/v0.2.0-alpha)"
    git tag -a v0.2.0-alpha "$release_commit" -m "Kintsugi v0.2.0-alpha"
    git show --no-patch v0.2.0-alpha
    git push origin refs/tags/v0.2.0-alpha

If the tag already exists, stop and investigate; do not force/move it.
No private signing key is needed or copied by this procedure. An annotated tag
and SHA-256 files are not cryptographic publisher signatures.

## Publish manually in GitHub — after final review only

1. Open https://github.com/Sayan-Parida/Kintsugi/releases/new.
2. Select the existing v0.2.0-alpha tag and confirm it resolves to the reviewed
   preparation commit. Title: **Kintsugi v0.2.0-alpha**.
3. Paste target/dist/RELEASE-NOTES.md into the description. Mark **prerelease**;
   do not present it as a stable/production release.
4. Attach only the four explicitly listed assets. Confirm filenames, sizes and
   SHA-256 values against the manifest from the same build.
5. Review the historical-engine attribution, host-only release tests, software-TPM
   limitations, trusted-observer assumptions and absence of production readiness.
6. Save a draft if review is pending. Click Publish release only after the final
   publication approval.

After publication, download all four assets into a new directory, verify
sha256sum -c SHA256SUMS and repeat the quickstart in a clean Linux user-local
environment. This post-publication check is intentionally not performed during
release preparation. Never use a guest or archived quote to manufacture a new
release qualification claim.
