# Сборка GeelyVoiceAssistant

## Что нужно

- JDK 17 или новее. На этой машине сборка шла с JBR 21.
- Android SDK с `compileSdk` 36. Путь к SDK лежит в `local.properties`, этот файл в git не входит.
- Оболочка Gradle уже в репозитории: `./gradlew`.

Речь — sherpa-onnx 2.0.4 и модель `sherpa-onnx-streaming-zipformer-small-ru-vosk-int8-2025-08-16` в `app/src/main/assets/sherpa-ru/`. Имя архива модели содержит `vosk`, потому что так опубликован официальный набор. Это не библиотека Vosk. Для этой модели нужен тип `zipformer2`. Файлы `tokens.txt` и `bpe.model` должны остаться несжатыми в APK. Декодер пока `greedy_search`, два потока, провайдер `cpu`. Модель речи в этой поставке не менялась.

`minSdk` равен 28. Вызовы новее Android 9 закрыты проверкой версии, в том числе `AudioRecordingConfiguration.isClientSilenced`.

KeywordSpotter в APK не входит. Класс есть в `sherpa-onnx-2.0.4.aar`, но официальный релиз `kws-models` и страница pretrained KeywordSpotter дают только китайские, английские и китайско-английские модели. Русской модели KeywordSpotter нет, фразу «привет джилли» на такой модели проверить нельзя. Текущая активация остаётся на распознавании sherpa-onnx и совпадении фразы по границам слов.

Vosk, его архив модели и выбор движка из этой поставки убраны. Старая резервная копия по-прежнему загружается: ключ `speech_engine` игнорируется. `arm64-v8a` остаётся в APK вместе с `armeabi-v7a` и `x86_64`.

## Команды

Из корня проекта:

```text
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

Готовый файл:

```text
app/build/outputs/apk/debug/app-debug.apk
```

В debug APK есть модель `sherpa-ru`, `arm64-v8a` и отладочные клипы `diag/`. Файлов Vosk в APK нет. Release APK эти клипы не содержит.

GitHub Actions проверяет обе сборки. Для локальной проверки release выполните

~~~sh
./gradlew :app:assembleRelease :app:testReleaseUnitTest :app:lintRelease
~~~

Локальный ключ release лежит в `local/gva-release.jks`, пароли — в `local/keystore.properties`. Оба файла остаются только на этой машине и в git не входят. Если этих файлов нет, подписанную сборку по-прежнему можно задать переменными `GVA_KEYSTORE` (абсолютный путь), `GVA_STORE_PASSWORD`, `GVA_KEY_ALIAS` и `GVA_KEY_PASSWORD`. Без ключа получается `app/build/outputs/apk/release/app-release-unsigned.apk`. Для обновления нужен тот же сертификат, что у установленного приложения. Диагностические записи и буфер последних трёх секунд микрофона доступны только в debug.

Установка на эмулятор Geely:

```text
adb -s emulator-5554 install -r app/build/outputs/apk/debug/app-debug.apk
adb -s emulator-5554 shell pm grant com.geely.voiceassistant android.permission.RECORD_AUDIO
```

Служба микрофона стартует только после выдачи `RECORD_AUDIO` и только когда приложение может поднять foreground service. После обновления пакета сначала открыть приложение.

`startForegroundService` означает только то, что запрос на запуск принят. `AssistantState` — одно состояние для службы, главного экрана и виджета, вместе с причиной ошибки. Пока запись не подтверждена, экран и виджет не пишут ожидание фразы. Движок и микрофон живут на одном рабочем потоке. Ограничение автозапуска службы микрофона на головном устройстве этой проверкой не доказано.

## Проверка без машины

Эмулятор: `emulator-5554`, 1440×1920.

Внешнее слушание:

```text
adb -s emulator-5554 shell am start -a com.geely.voiceassistant.LISTEN -n com.geely.voiceassistant/.ListeningActivity
```

Повторите LISTEN до окончания сессии. В журнале GvaVoice должны появиться один старт и одно завершение без распознанной команды. При включённом приглушении проверьте восстановление звука по GvaSessionAudio и на слух. SHOW_ISLAND только показывает активную сессию. Целевая версия для проверки — Android 11 (API 30).

Отладочная фраза, приёмник не экспортирован, на эмуляторе нужен root shell. Фразу с пробелом передавать в кавычках:

```text
adb -s emulator-5554 shell su 0 am broadcast -n com.geely.voiceassistant/.DebugPhraseReceiver -a com.geely.voiceassistant.DEBUG_PHRASE --es phrase "'какая температура'"
```

Если на устройстве нет ECarX, команда автомобиля отвечает «Машина сейчас недоступна» и не роняет приложение. По умолчанию ответ приходит уведомлением, без речи. Фраза активации по умолчанию — «привет джилли», её можно сменить в настройках. Настоящий ECarX, пассажирское сиденье, кнопка руля и климатический отступ проверяются на головном устройстве.

Резервная копия выгружается кнопкой «Выгрузить копию» и читается кнопкой «Загрузить копию». Копия сначала проверяется, и только потом текущие настройки очищаются. Запись идёт через временный файл. В настройки попадают только известные ключи. Старая копия с `speech_engine` тоже загружается, этот ключ не применяется. В release-сборке полный текст распознавания и текст ответа в журнал не пишутся. Debug-сборка эти строки оставляет. Для паузы чужой музыки нужен доступ к уведомлениям. Его можно выдать командой:

```text
adb -s emulator-5554 shell cmd notification allow_listener com.geely.voiceassistant/com.geely.voiceassistant.MediaListenerService
```

Неэкспортированные экраны настроек открываются из самого приложения, не через `adb -s emulator-5554 shell am start`.

Диагностика микрофона в debug-сборке:

```text
adb -s emulator-5554 shell am start -n com.geely.voiceassistant/.MicAsrDiagnosticActivity --ez wav true
```

Эта проверка подаёт WAV прямо в sherpa-onnx, без `AudioRecord`. Клипы синтезированы голосом Milena и не взяты из Jarvis. На `emulator-5554` до модели, decode, endpoint и итогового текста дошли «привет джилли», «какая температура», «включи кондиционер», «выключи кондиционер», «увеличь громкость» и «открой навигацию». Вторая фраза после `resetUtterance` тоже распознаётся.

## Виртуальный микрофон на macOS

Целевое головное устройство работает на Android 11. На этом Mac для проверки установлен Geely_API_30, ARM64, AOSP, 1440×1920, 160 dpi. Для воспроизведения теста нужны Python 3, grpcio и grpcio-tools. Из корня проекта запустите эмулятор в отдельном терминале. Порты должны быть свободны.

~~~sh
export ANDROID_HOME="$HOME/Library/Android/sdk"
"$ANDROID_HOME/emulator/emulator" -avd Geely_API_30 -port 5558 -no-window -no-snapshot -gpu swiftshader -cores 2 -no-boot-anim -no-audio -grpc 8588 -grpc-use-token
~~~

При первом запуске после загрузки установите APK, откройте приложение и разрешите запись. Следующие команды предназначены для тестового AVD Android 11. Флаг -g выдаёт разрешения тестовому приложению. По умолчанию должны быть включены активация «привет джилли», уведомление ответа и приглушение звука.

~~~sh
"$HOME/Library/Android/sdk/platform-tools/adb" -s emulator-5558 install -r -g app/build/outputs/apk/debug/app-debug.apk
"$HOME/Library/Android/sdk/platform-tools/adb" -s emulator-5558 shell am start -n com.geely.voiceassistant/.MainActivity
sleep 5
python3 tools/check_emulator_mic.py Geely_API_30
~~~

Скрипт генерирует временные привязки к локальному emulator_controller.proto и подаёт WAV через gRPC injectAudio. Проверяет активацию, уведомление, завершение, возврат аудиофокуса и сохранение процесса. В debug дополнительно сверяет текст команды. В release текст скрыт, поэтому дополнительно проверьте уведомление. Первый сценарий запрашивает температуру, второй выключает кондиционер, третий включает его одной фразой вместе с активацией. При отсутствии ECarX ожидается «Машина сейчас недоступна». На Android 11 тестовая сборка может использовать ECarXEmulator с тем же сертификатом. В release этого загрузчика нет.

Параметр -no-audio отключает физическое аудиоустройство Mac. Он обходит зависание CoreAudio на этом компьютере и не мешает injectAudio. Для визуальной проверки можно убрать -no-window. При повторном запуске AVD проверьте серийный номер через adb devices.

## Автозапуск

На Android 9 проверена запись после загрузки. На Android 11 служба после загрузки стартует, но система не даёт ей микрофон, пока приложение в фоне. После отказа процесс завершается, и уведомление предлагает нажать его, чтобы включить микрофон. Нажатие уведомления или виджета запускает запись без открытия экрана приложения. На Android 14 и выше после загрузки или обновления используется уведомление. При запрете уведомлений откройте приложение вручную. См. [ограничения Android на запуск служб микрофона](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start).

Проверки на автомобиле перечислены в [TECH_DEBT.md](../TECH_DEBT.md).
