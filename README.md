# Сейф паролей (Native Android)

Простое нативное Android-приложение для локального хранения паролей на Kotlin и Jetpack Compose с поддержкой входа по отпечатку пальца и опциональным мастер-паролем.

## Возможности

- **Вход по отпечатку пальца (`BiometricPrompt` + `AndroidKeyStore`)** без необходимости придумывать мастер-пароль.
- **Опциональный мастер-пароль** (`PBKDF2WithHmacSHA256`, 210 000 итераций) — можно задать при создании сейфа, добавить позже в настройках или удалить, если включена биометрия.
- **Быстрый доступ без пароля** (ключ в `AndroidKeyStore` без запроса биометрии), если на устройстве не настроен отпечаток и пользователь не хочет задавать пароль.
- **Локальное шифрование** всех записей алгоритмом **AES-256-GCM** в приватной директории приложения (`filesDir/vault.enc`).
- **Управление записями:** добавление, редактирование, удаление, поиск по названию/логину/URL, копирование логина и пароля (с пометкой `EXTRA_IS_SENSITIVE` на Android 13+).
- **Генератор паролей** на базе `SecureRandom` с настройкой длины и наборов символов.
- **Защита экрана:** `FLAG_SECURE` (запрет скриншотов и скрытие в списке недавних приложений) и автоблокировка при сворачивании приложения.

## Структура проекта

- `app/src/main/java/com/vault/passwordmanager/MainActivity.kt` — точка входа (`FragmentActivity`), настройка `FLAG_SECURE`, автоблокировка при уходе в фон.
- `app/src/main/java/com/vault/passwordmanager/data/model/PasswordEntry.kt` — модели данных и сериализации.
- `app/src/main/java/com/vault/passwordmanager/data/crypto/CryptoManager.kt` — `PBKDF2WithHmacSHA256` и `AES/GCM/NoPadding`.
- `app/src/main/java/com/vault/passwordmanager/data/crypto/BiometricKeystoreManager.kt` — работа с `AndroidKeyStore` и `BiometricManager`.
- `app/src/main/java/com/vault/passwordmanager/data/crypto/PasswordGenerator.kt` — генератор случайных паролей.
- `app/src/main/java/com/vault/passwordmanager/data/storage/VaultStorage.kt` — атомарное чтение/запись зашифрованного хранилища и обёрнутых ключей.
- `app/src/main/java/com/vault/passwordmanager/ui/` — `VaultViewModel`, `BiometricPromptRunner`, тема и Compose-экраны (`SetupScreen`, `UnlockScreen`, `VaultListScreen`, `EntryEditorDialog`, `SettingsDialog`).
- `app/src/test/java/com/vault/passwordmanager/` — unit-тесты криптографии, генератора паролей и хранилища.

## Сборка и запуск

1. Откройте папку проекта в **Android Studio** (AGP 8.7.3, Gradle 8.9, JDK 17).
2. Выполните Gradle Sync.
3. Запустите unit-тесты (`./gradlew testDebugUnitTest`) или соберите APK (`./gradlew assembleDebug`).
