# Working in geryonOS

## Finished work goes up as a pull request

When you are done coding a feature or fix, **always commit it, push the branch and open a pull request** against `main`. Do this without being asked.

- Work is not done while it only exists in a working tree or worktree, even if it is already installed on a phone.
- Open the PR even if something could not be tested; say what was not tested in its description.
- Don't merge the PR unless asked.

## Before opening it

```bash
cd android && JAVA_HOME=/opt/homebrew/opt/openjdk@17 ./gradlew :app:testDebugUnitTest :app:assembleDebug
```

If the change touches `ios/`, also:

```bash
cd ios/GeryonCore && swift test
cd ios && xcodebuild -project Geryon.xcodeproj -scheme Geryon -destination 'generic/platform=iOS Simulator' -derivedDataPath build/dd CODE_SIGNING_ALLOWED=NO build
```

After adding or moving files under `ios/`, run `xcodegen` there and commit the regenerated project.

Build, layout and architecture notes are in [README.md](README.md).
