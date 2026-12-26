# SavePass — персональный менеджер паролей с синхронизацией через Google Drive

Нативное Android-приложение на **Kotlin + Jetpack Compose** (minSdk 26, targetSdk 35).
Локальное хранилище шифруется (Android Keystore + Jetpack Security / AES-256-GCM),
резервные копии выгружаются в скрытую папку **AppData** Google Drive.

## Возможности

- **Хранилище аккаунтов**: название сервиса, логин/email, пароль, URL, заметки,
  категория и теги; добавление / редактирование / удаление (в корзину-надгробие для синка).
- **Быстрый ввод**: список записей с поиском по первой букве, сортировка по названию
  и дате изменения; просмотр пароля со скрытием по умолчанию («глаз»); копирование
  логина/пароля/URL с **автоочисткой буфера обмена через 60 секунд**.
- **Autofill**: системная интеграция (AutofillService) — подстановка логина/пароля
  в браузерах и других приложениях **в один тап с подтверждением биометрией**.
- **Шифрование**: мастер-ключ в Android Keystore; данные шифруются через
  Jetpack Security (EncryptedFile / Tink, AES-256-GCM); ключ данных дополнительно
  обёрнут PBKDF2-ключом мастер-пароля (310 000 итераций). Файл базы не содержит
  открытых секретов.
- **Синхронизация с Google Drive**: только скрытая папка AppData
  (`DriveScopes.DRIVE_APPDATA`), файл `vault_<метка времени>.dat`
  (JSON → GZIP), хранение **5 последних версий**.
  Триггеры: кнопка, автосинхронизация после изменений (дебаунс 30 с через
  WorkManager), проверка более новой версии при запуске с диалогом
  «Скачать с облака / Оставить локальную / Объединить».
- **Защита доступа**: разблокировка биометрией (BiometricPrompt) с fallback на PIN,
  автоблокировка через 60 секунд в фоне, запрет скриншотов (`FLAG_SECURE`),
  скрытие/размытие в списке недавних приложений.
- **Генератор паролей**: длина 8–64, наборы символов, исключение похожих символов,
  индикатор надёжности, авто-предложение сильного пароля при создании записи.
- **Качество**: MVVM + Clean Architecture (data/domain/ui), Hilt, Coroutines + Flow,
  DataStore, WorkManager (устойчив к убийству процесса, exponential backoff),
  Material 3, тёмная/светлая тема, поддержка больших шрифтов, локализация ru/en.

## Схема потока данных

```mermaid
flowchart TD
    UI["UI (Jetpack Compose)"] --> VM["ViewModels"]
    VM --> UC["Domain UseCases"]
    UC --> REPO["VaultRepository"]
    REPO --> CIPHER["FieldCipher: AES-256-GCM"]
    CIPHER --> ROOM[("Room vault.db — чувствительные поля только шифротекст")]
    MP["Мастер-пароль (не хранится)"] -->|"PBKDF2-HMAC-SHA256, 310k итераций"| KEK["KEK — только в RAM"]
    KEK -->|"AES-GCM wrap"| DEK["DEK 256 бит"]
    KS["Android Keystore"] -->|"EncryptedFile (Jetpack Security / Tink)"| DEK
    ROOM -->|"JSON → GZIP → vault_&lt;timestamp&gt;.dat"| SYNC["SyncEngine + WorkManager"]
    SYNC --> DRIVE[("Google Drive AppData — скрытая папка, 5 последних версий")]
    DRIVE -->|"проверка более новой версии при запуске, мердж"| SYNC
    SYNC --> REPO
```

Ключевая идея: **DEK никогда не покидает устройство в расшифрованном виде**.
В облако уезжает уже зашифрованный (на уровне полей) + gzip-упакованный файл, а
вместе с ним — PBKDF2-параметры и обёрнутая мастер-паролем копия DEK, что
позволяет восстановить хранилище на новом устройстве, зная только мастер-пароль.

## Структура проекта

```
app/src/main/java/com/example/savepass/
├── core/                     # криптография и порты
│   ├── crypto/               # KeyDerivation (PBKDF2), FieldCipher (AES-GCM),
│   │                         # VaultKeyManager (EncryptedFile), VaultCrypto (сессия)
│   └── sync/                 # SyncScheduler (порт синхронизации)
├── data/
│   ├── local/                # Room: EntryEntity, EntryDao, VaultDatabase, мапперы
│   ├── repository/           # VaultRepositoryImpl
│   ├── settings/             # DataStore: настройки + KeyMaterial
│   ├── backup/               # BackupCodec: vault.dat (JSON→GZIP), ключ-материал
│   ├── drive/                # Drive API v3 (AppData), GoogleAuthManager
│   ├── sync/                 # SyncEngine, VaultMerger (чистая логика мерджа)
│   └── work/                 # WorkManager: VaultSyncWorker, дебаунс-планировщик
├── domain/
│   ├── model/                # VaultEntry, категории, сортировка
│   ├── repository/           # интерфейс репозитория
│   ├── usecase/              # UseCase'ы (наблюдение, сохранение, синк, генерация)
│   └── security/             # PasswordGenerator + оценка надёжности
├── ui/                       # Compose: онбординг, разблокировка, список,
│                             # просмотр, редактор+генератор, настройки, тема
└── autofill/                 # AutofillService, парсер структуры, auth-activity
```

## Сборка

```bash
./gradlew assembleDebug      # Windows: gradlew.bat assembleDebug
./gradlew test               # unit-тесты
```

Unit-тесты: `KeyDerivationTest` (PBKDF2 + wrap/unwrap DEK), `FieldCipherTest`
(AES-GCM roundtrip, защита от подмены), `VaultMergerTest` (логика объединения),
`VaultRepositoryTest` (шифрование на границе, tombstone, триггеры синка),
`PasswordGeneratorTest`.

## Настройка Google Cloud Console (для синхронизации)

Синхронизация использует **Google SignIn + Drive REST API v3 со scope
`drive.appdata`** — доступ только к скрытой папке приложения.

1. **Создайте проект** в [Google Cloud Console](https://console.cloud.google.com/).
2. **Включите Drive API**: *APIs & Services → Library → Google Drive API → Enable*.
3. **OAuth consent screen**: тип *External*; заполните название приложения и
   почту разработчика; в скоупы попадёт `.../auth/drive.appdata`;
   добавьте свою почту в **Test users** (пока приложение в тестовом режиме).
4. **Создайте OAuth-клиент типа Android**: *APIs & Services → Credentials →
   Create credentials → OAuth client ID → Application type: Android*:
   - **Package name**: `com.example.savepass`
   - **SHA-1** от debug-подписи:

     ```bash
     # Windows (PowerShell/cmd)
     keytool -list -v -keystore "%USERPROFILE%\.android\debug.keystore" ^
       -alias androiddebugkey -storepass android -keypass android

     # macOS / Linux
     keytool -list -v -keystore ~/.android/debug.keystore \
       -alias androiddebugkey -storepass android -keypass android
     ```

     либо в Android Studio: *Gradle → app → Tasks → android → signingReport*.
5. **google-services.json не требуется**: приложение не использует Firebase —
   OAuth-клиент сопоставляется по package name + SHA-1 автоматически.
   Если позже подключаете Firebase (Crashlytics и т.п.), скачайте
   `google-services.json` и положите его в **`app/`**.
6. Никаких API-ключей в коде нет; первый запуск синхронизации покажет
   стандартный Google-диалог выдачи доступа к скрытой папке AppData.

## Где что хранится на устройстве

| Артефакт | Расположение | Защита |
|---|---|---|
| База записей | `databases/vault.db` (Room) | чувствительные поля — AES-256-GCM шифротекст |
| Ключ данных (DEK) | `files/vault_dek.bin` | EncryptedFile (Tink), ключ в Android Keystore |
| Обёртка DEK (PBKDF2) | DataStore `savepass_settings` | расшифровывается только мастер-паролем |
| Облачная копия | Drive **AppData**/`vault_<ts>.dat` | шифротекст полей + gzip, 5 версий |

Всё перечисленное исключено из платформенных бэкапов (`backup_rules.xml`,
`data_extraction_rules.xml`), скриншоты запрещены (`FLAG_SECURE`).

## Восстановление на новом устройстве

1. Установите приложение, задайте **тот же мастер-пароль** (или введите его
   на экране разблокировки).
2. Подключите тот же аккаунт Google.
3. При запуске появится диалог «В облаке более новая копия» — выберите
   «Скачать с облака» (полное восстановление) или «Объединить»
   (объединение по меткам времени, newest-wins, надгробия учитываются).

## Импорт из CSV

Настройки → «Импорт паролей»: файл, экспортированный из Google Password Manager,
Chrome, Bitwarden, 1Password или другого менеджера (CSV), импортируется в
шифрованное хранилище. Дубликаты (название + логин) пропускаются, категория
подбирается автоматически. Конвенция имени релизного APK для апдейтера —
`SavePass-vX.Y.Z-*.apk`.

## Обновления из приложения

Вкладка «Защита» → раздел «Обновления»: приложение проверяет последний релиз на
GitHub (`/releases/latest`) и сравнивает тег `vX.Y.Z` с текущей `versionName`.
Если вышла более новая версия — появляется карточка «Доступна версия» с кнопкой
«Скачать и установить»: APK загружается в приватную папку приложения и передаётся
системному установщику. Android 8+ единожды попросит разрешение «установка
неизвестных приложений» для SavePass — после подтверждения нажмите «Установить».

Правила релизов, на которые рассчитан апдейтер:

- тег строго в формате `vX.Y.Z` (сравнение числовое);
- релиз содержит APK-ассет (любое имя, суффикс `.apk`);
- `versionName` в Gradle соответствует публикуемому тегу.

## Известные ограничения

- Объединение между устройствами с **разными** мастер-паролями невозможно
  (DEK несовместим) — используйте «Скачать с облака» с мастер-паролем
  резервной копии.
- Автосохранение логинов из чужих приложений не реализовано (только подстановка).
- Для синхронизации на устройстве должен быть аккаунт Google.
