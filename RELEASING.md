# Выпуск 4.0.0

## До слияния

- [ ] Сверить versionName 4.0.0 и versionCode 17 в app/build.gradle с предыдущим выпуском 3.0.8 (15).
- [ ] На последнем коммите проверить Android CI и журнал предпросмотра Cloudflare. Рабочий API обновляется отдельно из teacher-api-dev. Сравнить worker/ и wrangler.jsonc с развёрнутой веткой.
- [ ] Проверить /sync/status для текущей недели и недели через 14 дней. Сверить занятия нескольких преподавателей с расписанием групп. Проверить состояния неполной и ещё не опубликованной недели.
- [ ] На Android проверить чистую установку и обновление поверх 3.0.8 с прежней подписью. Сравнить сертификаты обоих APK через apksigner verify --print-certs. Проверить выбор роли, сохранение группы, подгруппы и темы, временный просмотр, работу без сети, уведомления и виджеты 2×2, 4×2, 4×4. Debug APK для проверки обновления подписанной версии не подходит.
- [ ] На iPhone проверить Safari и Scriptable с обоими профилями и сменой недели.

## Проверки из корня проекта

Нужны JDK 17, Android SDK 36 и Node.js 24. test-core.cjs также обращается к API колледжа через Worker.

```bash
bash gradlew --no-daemon :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
node --test worker/worker.test.mjs
node docs/test-core.cjs
node docs/test-subjects.cjs
node docs/test-teachers.cjs
node docs/test-widget-profiles.cjs
node docs/build-widget.cjs
git diff --exit-code -- docs/widgets/NothingSchedule.js
cmp LICENSE app/src/main/assets/LICENSE
```

Отдельно на устройстве или эмуляторе запустить `bash gradlew :app:connectedDebugAndroidTest`. Для локальной релизной сборки в Windows есть build-release.ps1.

## Публикация после одобрения

1. Проверить наличие секретов Actions ANDROID_SIGNING_KEY_BASE64 и ANDROID_SIGNING_PASSWORD для прежнего ключа PKCS12 с псевдонимом nothing-schedule. Хранить резервную копию ключа отдельно. Не добавлять ключ и пароль в Git.
2. После слияния проверить Android CI на main и обновление GitHub Pages, включая скрипт виджета.
3. Для 4.0.0 слияние в main с изменением app/build.gradle автоматически запускает сборку, создание тега и публикацию. Для следующих версий отправить соответствующий тег после проверки main.
4. Проверить результат release.yml, подпись и контрольную сумму скачанного APK, LICENSE и NOTICE. При выпуске 4.0.0 из main описание загружается из CHANGELOG.md автоматически. Существующий выпуск workflow не перезаписывает.
