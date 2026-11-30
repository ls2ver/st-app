# 구현 메모

- APK 안에 `assets/launch-termux.sh`를 포함하고, 앱이 Base64로 인코딩해 Termux bash에 전달합니다. 기존 프로젝트처럼 외부에서 `~/start-st.sh`를 별도로 만들어야 하는 구조를 제거했습니다.
- `npx`와 `npm`은 Termux PREFIX의 절대 경로로 호출합니다.
- API 4141과 SillyTavern 8000의 HTTP 상태를 확인해 이미 실행 중인 서버를 중복 실행하지 않습니다.
- 앱은 WebView에서 SillyTavern만 표시하고, 초기 화면에서 서버 상태와 재시도 버튼을 제공합니다.
- Termux의 `allow-external-apps=true`와 Android `RUN_COMMAND` 권한은 Termux 보안 경계이므로 사용자 설정이 필요합니다.
