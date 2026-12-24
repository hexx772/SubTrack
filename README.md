<div align="center">

# SubTrack

**Подписки и траты в одном приложении для Android.**
Напомнит о списании заранее, сам запишет покупки из уведомлений банка и поселит кота на главный экран.

[![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)](#установка)
[![Material 3](https://img.shields.io/badge/Material-3-6750A4)](#виджеты)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.1-7F52FF?logo=kotlin&logoColor=white)](#для-разработчиков)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue)](LICENSE)
[![Donate](https://img.shields.io/badge/donate-DonationAlerts-F57D07)](https://www.donationalerts.com/r/hashonq1)

**[Скачать APK](../../releases/latest)** · [Возможности](#возможности) · [Виджеты](#виджеты) · [Установка](#установка) · [Поддержать](#поддержать-проект) · [English](#english)

<img src="docs/screenshots/home.png" width="24%" alt="Главная: подписки за месяц и год, траты">
<img src="docs/screenshots/spending.png" width="24%" alt="Траты, доходы, баланс и долги">
<img src="docs/screenshots/subscriptions.png" width="24%" alt="Список подписок с пересчётом валют">
<img src="docs/screenshots/statistics.png" width="24%" alt="Статистика по категориям">

</div>

---

## Возможности

- 🔔 **Напоминания о списании.** За 1, 2, 3 дня или за неделю. Прямо из уведомления можно перейти к отмене подписки или попросить напомнить позже.
- 💱 **Разные валюты.** Каждая подписка хранится в своей валюте, а итоги считаются в вашей. Курсы обновляются сами, без интернета работают встроенные.
- 🧾 **Траты записываются сами.** Приложение читает уведомления банков, кошельков и SMS, понимает сумму, магазин и категорию. Рекламу отсеивает.
- 🏦 **Любой банк.** Известные банковские приложения учитываются сразу. Незнакомое приложение добавится само, если пришлёт явную банковскую операцию (выполненная операция, сумма с валютой и номер карты или остаток): вы получите одно тихое уведомление с кнопкой «Не учитывать». В **Настройки → Траты → Банки и источники** любое приложение можно выключить или добавить.
- ❓ **Банк не прислал сумму?** Приложение посчитает её по разнице баланса или спросит прямо в шторке. Сумму можно запомнить для этого магазина.
- 👥 **Совместные траты.** Заплатили за всех: разделите расход поровну или вручную, и приложение запомнит, кто сколько должен.
- 📅 **Итог года.** Сколько подписки стоят за год, какие самые дорогие и сколько уже оплачено.
- 🔎 **Поиск подписок.** По уведомлениям, установленным приложениям, повторяющимся списаниям и тексту чека через «Поделиться». Без вашего подтверждения ничего не добавляется.
- 📊 **Статистика.** Категории, прогноз на 6 месяцев и календарь платежей.
- 🎨 **Material 3.** Цвета от обоев на Android 12+, светлая и тёмная темы. Интерфейс на русском и английском.

<div align="center">
<img src="docs/screenshots/year.png" width="30%" alt="Итог года">
&nbsp;
<img src="docs/screenshots/debts.png" width="30%" alt="Долги по совместным тратам">
</div>

## Виджеты

Восемь виджетов: подписки за месяц, ближайшие списания, следующий платёж, траты за день и за месяц, доходы и расходы, последние операции, категории.

В каждый можно поселить кота: четыре лежат, четыре сидят. Вариант «Без кота» тоже есть.

<div align="center">
<img src="docs/screenshots/widgets-home.png" width="30%" alt="Виджеты на главном экране">
&nbsp;
<img src="docs/screenshots/widgets-1.png" width="30%" alt="Выбор виджета: доходы и расходы, подписки за месяц">
&nbsp;
<img src="docs/screenshots/widgets-2.png" width="30%" alt="Выбор виджета: следующий платёж, траты за день, категории">
</div>

> Скриншоты сняты в эмуляторе, данные на них тестовые.

## Установка

1. Скачайте `SubTrack.apk` со страницы [**Releases**](../../releases/latest) и откройте на телефоне. Нужен Android 8.0 или новее.
2. Разрешите установку из этого источника, когда Android спросит.
3. Чтобы траты записывались сами, включите доступ к уведомлениям: в приложении **Настройки → Траты**.

**Переключатель доступа не нажимается?** Android 13+ ограничивает приложения не из магазина. Откройте информацию о приложении SubTrack, нажмите **⋮ → Разрешить ограниченные настройки** и попробуйте снова.

Без доступа к уведомлениям приложение тоже работает, просто всё добавляется вручную.

> APK подписан отладочным ключом, в Google Play приложения нет.

## Приватность

- Нет аккаунта, своего сервера, рекламы и аналитики. База хранится на телефоне.
- В интернет приложение ходит только за курсами валют: `open.er-api.com`, запасной источник `cdn.jsdelivr.net`. Ваши данные туда не отправляются.
- Для трат текст уведомления не сохраняется: только сумма, место, время и обезличенный отпечаток сообщения.
- Чтобы учесть любой банк, приложению видны названия и значки всех установленных приложений с ярлыком. Этот список никуда не отправляется.
- «Нераспознанные сообщения» выключены по умолчанию. Если включить, на телефоне хранятся до 20 сообщений о деньгах, которые не записались (7 дней, не попадают в резервную копию, коды подтверждения не сохраняются). Отправить пример можно только вручную: цифры и имена в нём скрыты, а точный текст показывается до отправки.
- Для найденных подписок в базе хранится фрагмент текста (до 300 символов), чтобы вы могли проверить находку.
- Если в Android включено резервное копирование, система может сохранить данные приложения в вашем аккаунте Google.

## Что стоит знать

- Банки пишут по-разному, поэтому часть сообщений может распознаться неточно. Запись можно исправить или отметить «Это не операция», и похожие уведомления больше не попадут в траты.
- Если банк и кошелёк сообщают об одной покупке, записывается одна операция.
- Android скрывает от сторонних приложений уведомления, похожие на коды подтверждения. Такие операции придётся добавить вручную.
- Режим экономии батареи может задержать напоминание.
- Синхронизации между устройствами пока нет.
- На Android ниже 12 виджеты выглядят проще.

## Для разработчиков

Kotlin, Jetpack Compose, Material 3, Room, WorkManager, DataStore и Glance. Сторонних библиотек для сети, графиков и внедрения зависимостей нет.

Нужны **JDK 17** и **Android SDK 35**. Путь к SDK укажите в `local.properties` (`sdk.dir=...`) или в `ANDROID_HOME`.

```bash
./gradlew assembleDebug        # отладочная сборка
./gradlew assembleRelease      # уменьшенная сборка, подписана отладочным ключом
./gradlew testDebugUnitTest    # 404 теста
```

В Windows вместо `./gradlew` используйте `gradlew.bat`.

<details>
<summary><b>Как устроено распознавание трат</b></summary>

```mermaid
flowchart LR
    N[Уведомление или SMS] --> P{Реклама?}
    P -->|да| X[Пропустить]
    P -->|нет| R[Сумма, место, категория]
    R --> A{Сумма есть?}
    A -->|да| D[Проверка на повтор]
    A -->|нет| B[Разница баланса, запомненная сумма или вопрос в шторке]
    B --> D
    D --> DB[(База на телефоне)]
    DB --> U[Приложение и виджеты]
```

</details>

Подробности: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md). История изменений: [CHANGELOG.md](CHANGELOG.md).

Нашли ошибку или банк, который не распознаётся? Создайте [issue](../../issues/new/choose). Прежде чем прикладывать текст уведомления, уберите из него личные данные.

## Поддержать проект

SubTrack бесплатный, код открыт. Если приложение пригодилось, можно сказать спасибо:

**[donationalerts.com/r/hashonq1](https://www.donationalerts.com/r/hashonq1)**. Донаты добровольные и ничего не открывают.

## Лицензия

Код распространяется по лицензии [MIT](LICENSE).

Рисунки котов (`art/cats` и `widget_cat_*` в ресурсах) под MIT **не** попадают: [все права сохранены](art/LICENSE.md), отдельно от приложения использовать их нельзя.

Названия сервисов принадлежат их владельцам, SubTrack с ними не связан. Приложение сделано с помощью Claude.

---

## English

**SubTrack** is a free subscription and spending tracker for Android 8.0+.

- Reminders before each charge, with a shortcut to cancel the subscription
- Multiple currencies converted to the one you choose
- Purchases recorded automatically from bank, wallet and SMS notifications, with ads filtered out
- Works with any bank: known bank apps count at once, an unknown one adds itself on a clear bank operation (one quiet notification with "Don't count"), and you can switch any app off or add one
- Optional on-device list of unrecognized money messages (off by default, masked before you share it)
- Shared expenses and debts, a yearly recap, statistics and a payment calendar
- Eight Material 3 home screen widgets, each with an optional cat
- No account, ads or analytics. The app goes online only for exchange rates

Get the APK from [Releases](../../releases/latest). It is signed with a debug key and is not on Google Play. The interface is available in English and Russian; bank message parsing is tuned mostly for Russian and Kazakhstani banks, with basic wording for Kyrgyz, Uzbek, Ukrainian, Belarusian, Azerbaijani, Armenian, Georgian and Turkish.

The code is MIT-licensed. The cat illustrations are not: all rights reserved. If you like the app, you can [support it on DonationAlerts](https://www.donationalerts.com/r/hashonq1).
