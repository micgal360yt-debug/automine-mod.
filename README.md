# AutoMine

Mod klientowy Fabric dla Minecraft Java Edition **1.21.11** (Java 21).

## Sterowanie
- `R` — włącza/wyłącza automatyzację.

## Działanie
- Kopie obsydian wskazany celownikiem.
- Po zniknięciu bloku czeka na podniesienie dropu.
- Wysyła naprzemiennie `/home` i `/home 2`.
- Czeka na zmianę pozycji (maksymalnie 15 sekund), następnie obraca postać, wyrzuca obsydian z ekwipunku i idzie do przodu.
- Co 3 minuty sprawdza głód; je tylko gdy poziom głodu jest niższy niż 18 i ma jedzenie na hotbarze.

## Wymagania
- Minecraft Java Edition 1.21.11
- Fabric Loader 0.18.1 lub nowszy
- Fabric API 0.141.5+1.21.11
- Java 21
- Gradle 8.14+ (Loom 1.14)

## Budowanie
W katalogu projektu uruchom `gradle build`. Gotowy JAR znajdzie się w `build/libs/`.

Uwaga: zachowanie komend `/home` i `/home 2` zależy od konfiguracji serwera. Czas oczekiwania na portal nadal jest opóźnieniem, ponieważ klient nie ma uniwersalnego sposobu potwierdzenia teleportacji przez portal na każdym serwerze.
