# Установка и первый запуск (для новичка)

Всё делается на вашем ПК. Нужно установить 3 вещи.

## 1. Java Development Kit 8
Скачайте **Temurin 8** (Adoptium) для вашей ОС и установите.
Проверка в командной строке:
```
java -version
```
Должно быть `1.8.0_...`. Если показано другое число, значит у вас стоит несколько Java.
Тогда укажите путь к Java 8 перед командами сборки.

Windows (PowerShell), пример:
```
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-8.0.xxx-hotspot"
```

## 2. Git
Скачайте с git-scm.com. Затем:
```
git clone https://github.com/doromere/stpr-despitechernobyl.git
cd stpr-despitechernobyl
```

## 3. IntelliJ IDEA Community (редактор кода)
1. Установите IntelliJ IDEA Community.
2. File > Open: выберите папку проекта, откройте как **Gradle-проект**.
3. В настройках Gradle (File > Settings > Build Tools > Gradle) выберите **Gradle JVM = JDK 8**.
4. Подождите, пока скачаются зависимости (первый раз 10–20 минут: идёт скачивание и обработка Minecraft).
5. Выполните один раз в терминале IDEA: `gradlew genIntellijRuns`, затем нажмите «обновить Gradle».

## Команды

| Команда | Что делает |
|---|---|
| `gradlew build` | Собирает мод в `build/libs/despitechernobyl-0.1.0.jar` |
| `gradlew runClient` | Запускает Minecraft с модом |
| `gradlew runServer` | Запускает тестовый сервер (нужно принять EULA в `run/eula.txt`) |
| `gradlew clean` | Очищает результаты сборки |
| `gradlew --refresh-dependencies` | Лечит проблемы с зависимостями |

На Linux/macOS пишите `./gradlew`.

## Как проверить, что всё работает
1. `gradlew runClient`.
2. Создайте мир в **творческом режиме**.
3. Откройте вкладку творческого инвентаря «Несмотря на Чернобыль».
4. Поставьте «Деревянный ящик», нажмите ПКМ: откроется инвентарь с лутом.
5. Закройте и откройте снова: лут тот же. Он обновится только через 10 минут (настройка в `ContainerType`).

Чтобы проверить респавн быстро, смотрите на ящик и вводите в чате (нужны права оператора; в творческом мире с читами они есть): `/dc info` (сколько осталось до обновления), `/dc refill` (обновить ящик, на который смотрите), `/dc refill 20` (все ящики в радиусе 20 блоков).

## Частые проблемы
- **«Unsupported class file major version»**: запущено не на JDK 8.
- **Ошибки кодировки русских букв**: проект собирается в UTF-8, ничего менять не нужно.
- **Нехватка памяти при первой настройке**: в `gradle.properties` значение `-Xmx3G` можно увеличить.
- **Фиолетово-чёрные квадраты вместо текстур / в логе `FileNotFoundException ... blockstates`**: ресурсы не попали в папку с классами. В `build.gradle` для этого стоит строка `sourceSets.main.output.resourcesDir = ...`. После правки сборки выполните `gradlew clean` и перезапустите игру.
- **В логе `Couldn't load loot table ... Missing name entry for pool`**: в таблице лута у каждого пула (`pools`) должно быть поле `"name"`. Это требование Forge 1.12.2.
