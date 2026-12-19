# Сборка GeelyVoiceAssistant

## Что нужно

- JDK 17 или новее. На этой машине сборка шла с JBR 21.
- Android SDK с `compileSdk` 35. Путь к SDK лежит в `local.properties`, этот файл в git не входит.
- Оболочка Gradle уже в репозитории: `./gradlew`.

Основной кандидат речи — sherpa-onnx 2.0.4 и модель `sherpa-onnx-streaming-zipformer-small-ru-vosk-int8-2025-08-16` в `app/src/main/assets/sherpa-ru/`. Для этой модели нужен тип `zipformer2`. Файлы `tokens.txt` и `bpe.model` должны остаться несжатыми в APK.

Запасной движок — Vosk Android 0.3.75 и официальный архив `vosk-model-small-ru-0.22.zip` в assets. Модель из APK Jarvis не использовать.

## Команды

Из корня проекта:

```text
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

Готовый файл:

```text
app/build/outputs/apk/debug/app-debug.apk
```

Установка на эмулятор Geely:

```text
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm grant com.geely.voiceassistant android.permission.RECORD_AUDIO
```

Служба микрофона стартует только после выдачи `RECORD_AUDIO` и только когда приложение может поднять foreground service. После обновления пакета сначала открыть приложение.

## Проверка без машины

Эмулятор: `emulator-5554`, 1440×1920.

Внешнее слушание:

```text
adb shell am start -a com.geely.voiceassistant.LISTEN -n com.geely.voiceassistant/.ListeningActivity
```

Отладочная фраза, приёмник не экспортирован, на эмуляторе нужен root shell. Фразу с пробелом передавать в кавычках:

```text
adb shell su 0 am broadcast -n com.geely.voiceassistant/.DebugPhraseReceiver -a com.geely.voiceassistant.DEBUG_PHRASE --es phrase "'какая температура'"
```

Если на устройстве нет ECarX, команда автомобиля отвечает «Машина сейчас недоступна» и не роняет приложение. По умолчанию ответ приходит уведомлением, без речи. Фраза активации по умолчанию — «привет джилли», её можно сменить в настройках. Настоящий ECarX, пассажирское сиденье, кнопка руля и климатический отступ проверяются на головном устройстве.

Резервная копия выгружается кнопкой «Выгрузить копию» и читается кнопкой «Загрузить копию». Для паузы чужой музыки нужен доступ к уведомлениям. Его можно выдать командой:

```text
adb shell cmd notification allow_listener com.geely.voiceassistant/com.geely.voiceassistant.MediaListenerService
```

Неэкспортированные экраны настроек открываются из самого приложения, не через `adb shell am start`.

## Что на эмуляторе не закрывается

Головного устройства в этой среде нет. Непроверенными остаются ECarX на машине, пауза по пассажирскому сиденью, кнопка руля, нижний отступ над климатической панелью OneOS, живой CarPlay и Android Auto, а также салонное сравнение sherpa-onnx и Vosk.

Голосовая активация фразой «привет джилли» на эмуляторе Geely не подтверждена. После обычной загрузки `emulator-5554` служба ждёт эту фразу, запись `VOICE_RECOGNITION` не заглушена, звонка нет. Воспроизведение клипа на Mac до микрофона эмулятора не доходит: сессия `source=wake` не начинается, в журнале гостя аудио HAL пишет ошибки чтения и вставляет тишину. Звук в qemu не подавался. Безопасная проверка без этой подачи: тот же клип модель `sherpa-ru` на хосте распознаёт как «привет джилли», тест `PhraseSplitTest` проходит. Окно эмулятора Geely при этой загрузке оставалось серым: хост не создал поверхность кадра. Гостевая система при этом отвечала, снимок изнутри показывал экран приложения.
