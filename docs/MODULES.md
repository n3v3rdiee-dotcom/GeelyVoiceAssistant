# Раскладка модулей

Корень: `app/src/main/java/com/geely/voiceassistant/`.

## Оболочка

| Место | Роль |
| --- | --- |
| `MainActivity` | Главный экран: фактическое состояние службы микрофона, «Говорить», последний ответ, список модулей. |
| `SettingsActivity` | Активация, речь, звук, доступ к уведомлениям, распознавание, оформление, сервис, выгрузка и загрузка копии. |
| `ListeningActivity` | Островок «Слушаю» и ярлык слушания. Микрофон сам не открывает. |
| `ShareAddressActivity` | Приём адреса из навигатора и из «Поделиться». |
| `AssistantService` | Один поток держит микрофон и движок: старт, стоп, перезагрузка, приём и сброс. Главный поток только ставит эти действия в очередь. По умолчанию ответ — уведомление. Речь включается в настройках. |
| `Actions` | Свои имена действий. `org.jarvis.VOICE` здесь нет. |

На карточке модуля на главном экране есть переключатель «Включён» и кнопка «Настройки модуля». Отдельного управления порядком модулей на этом экране нет.

## Голос

| Место | Роль |
| --- | --- |
| `speech/SpeechEngine` | Общий интерфейс движка. |
| `speech/SherpaEngine` | Основной кандидат. |
| `speech/VoskEngine` | Запасной движок. Конец фразы берётся из сохранённого результата `acceptWaveForm`, без повторного `getResult()`. |
| `voice/MicCapture` | Один захват 16 кГц. Ошибки чтения и `ERROR_DEAD_OBJECT` переоткрывают запись с паузой. Повтор и диагностика идут по `elapsedRealtime`. В журнал раз в секунду пишутся состояние записи, RMS, пик, нулевые буферы, промежуточный текст и совпадение фразы. |
| `AssistantState` | Одно состояние для службы, главного экрана и виджета. В нём есть причина ошибки. Принятый `startForegroundService` сам по себе запись не подтверждает. |
| `voice/CabinMicPolicy` | Звонок и именная чужая запись ставят активацию на паузу. Безымянный клиент, CarPlay и Android Auto — нет. |
| `voice/SessionAudio` | Приглушение или пауза чужого звука на время сессии и возврат после неё. |
| `voice/PhraseSplit` | Разбор цепочки, не больше пяти команд. |

## Команды

`command/CommandRouter` сначала отдаёт фразу скрипту или ярлыку, затем модулю.

| Модуль | Экран |
| --- | --- |
| `CarModule` | `CarSettingsActivity` |
| `CallsModule` | `CallsSettingsActivity` |
| `BrowserModule` | `BrowserSettingsActivity` |
| `PlayerModule` | `PlayerSettingsActivity` |
| `NavigationModule` | `NavigationSettingsActivity` |
| `ScriptsModule` | `ScriptsActivity`, `ScriptEditActivity` |
| `ShortcutsModule` | `ShortcutsSettingsActivity`, `ShortcutPickerActivity` |
| `YandexModule` | `YandexNaviSettingsActivity`. На главном списке скрыт. |

`car/CarAdapter` — единственный вход в ECarX. `car/CarCatalog` хранит семейства команд и отличия моделей Atlas, Preface и Monjaro. Номера свойств в `car/CarIds` предварительные, пока их не сверят на головном устройстве.

## Данные и виджет

| Место | Роль |
| --- | --- |
| `store/SettingsStore` | Настройки приложения, файл `gva_settings`. |
| `store/UserLibrary` | Скрипты, ярлыки, закладки, синонимы, адреса и свой формат копии. |
| `widget/VoiceWidgetProvider` | Карточка на рабочем столе Atlas. Ширина по умолчанию 480 dp, высота 88 dp. |
| `widget/VoiceWidgetVisibility` | Видна ли карточка на домашнем экране. |
| `ui/Graphite` | Свои графитовые экраны. Нижний отступ 150 px под климатическую панель. |

Резервная копия своего формата выгружается и загружается из настроек. Вкладка обновления в эту поставку не входит.
