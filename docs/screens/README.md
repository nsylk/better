# Снимки экранов

Кадры 1920 × 1080, собраны на JVM (Robolectric и Roborazzi) из настоящего кода оболочки на Mock-данных. Имя: `<артборд>-<код темы>.webp`, коды в разделе 9 [UI-спеки](../06-ui-spec.md).

```bash
./gradlew :app:testDebugUnitTest -Pscreens=all             # все экраны
./gradlew :app:testDebugUnitTest -Pscreens='Page-Car.*'    # по имени артборда
```

Не из приложения: нижняя штатная панель и окна в слотах. Это картинки из `design/canvas/assets`, живой картинки в Mock нет.
