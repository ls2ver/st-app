# SillyTavern Mobile (Android + Termux)

갤럭시에서 Termux로 실행 중인 SillyTavern을 앱 내부 WebView로 여는 Android 앱입니다.

앱 실행 시 Termux `RunCommandService`를 통해 내장된 런처 스크립트를 전달하고, 아래 두 서버를 자동으로 시작합니다.

- SillyTavern: `~/SillyTavern`에서 `npm start` (기본 주소 `http://127.0.0.1:8000`)
- Copilot API: `npx --yes copilot-api@latest start` (기본 주소 `http://127.0.0.1:4141`)

이미 서버가 응답 중이면 중복 실행하지 않습니다. 런처 스크립트는 APK assets에 포함되어 있어 `~/start-st.sh`를 미리 만들 필요가 없습니다.

## 필요한 환경

1. Android의 Termux 앱 (공식 F-Droid 또는 Termux GitHub 배포본 권장)
2. Termux 안에 Node.js/npm/npx 설치
3. 기존 SillyTavern 설치 경로가 정확히 `~/SillyTavern`
4. SillyTavern이 `npm start`로 정상 실행되는 상태
5. Copilot API 로그인 정보가 Termux의 npx 실행 환경에 이미 준비된 상태

Termux에서 아직 Node.js가 없다면:

```bash
pkg update
pkg install nodejs-lts curl
```

## 최초 1회 Termux 설정 (필수)

외부 Android 앱이 Termux 명령을 실행할 수 있도록 허용해야 합니다.

1. Termux에서 `nano ~/.termux/termux.properties` 실행
2. 아래 줄을 추가하거나 기존 값을 `true`로 변경

```properties
allow-external-apps = true
```

3. 저장 후 Termux를 완전히 종료하고 다시 실행
4. SillyTavern Mobile 첫 실행 때 Termux 명령 실행 권한을 허용
   - 권한 팝업이 나타나지 않으면 Android 설정 → 애플리케이션 → SillyTavern Mobile → 권한 → 추가 권한에서 **Run commands in Termux environment**를 허용

`allow-external-apps`는 Termux 외부 앱이 Termux 권한으로 명령을 실행할 수 있게 하는 보안 설정입니다. 신뢰하는 앱에만 허용하세요.

## 앱 실행

SillyTavern Mobile 아이콘을 누릅니다. 앱이 Termux에 런처를 전달하고 두 서버를 시작한 다음 `http://127.0.0.1:8000`을 WebView로 엽니다.

로그 위치:

- `~/.sillytavern-mobile/logs/launcher.log`
- `~/.sillytavern-mobile/logs/copilot-api.log`
- `~/.sillytavern-mobile/logs/sillytavern.log`

앱은 서버를 종료하지 않습니다. Android의 배터리 최적화가 Termux를 중지시키지 않도록 Termux의 배터리 사용을 **제한 없음/최적화 제외**로 설정하는 것을 권장합니다.

## GitHub에서 APK 받기

1. 이 프로젝트를 GitHub 저장소의 `main` 브랜치에 업로드합니다.
2. 저장소의 **Actions** 탭에서 **Build Android APK** 워크플로를 선택합니다.
3. **Run workflow**를 누릅니다.
4. 빌드가 끝나면 실행 결과 하단의 **Artifacts**에서 `SillyTavern-Mobile-debug`를 다운로드합니다.
5. ZIP 안의 `app-debug.apk`를 갤럭시에서 설치합니다.

푸시할 때마다 자동으로 빌드되며, Actions artifact는 14일간 보관됩니다.

## 빌드 정보

- Android applicationId: `com.ls2ver.sillytavernmobile`
- minSdk: 26 (Android 8.0)
- compileSdk: 35
- targetSdk: 32
- Debug APK는 GitHub Actions에서 생성됩니다.
