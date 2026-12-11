# Spring Boot сервисін Spring Security арқылы қорғау

Жоба — жадтағы жеке жазбалар сервисі. Мини-сайт сол сервистің HTTP API-іне сұраныс жібереді.
Сервер қайта іске қосылғанда жаңа аккаунттар мен жазбалар өшіп, бастапқы деректер қалпына келеді.

## Windows жүйесінде іске қосу

1. ZIP архивін толық шығарыңыз. JDK 17 немесе жаңарақ нұсқа қажет.
2. `Start.bat` ашыңыз немесе жоба бумасынан PowerShell-де `.\Start.bat` орындаңыз.
3. Сервер іске қосылғанда браузерден **http://127.0.0.1:8085** ашыңыз.

| Логин | Демо құпиясөз | Рөл |
|---|---|---|
| user1 | `DemoUser1!` | USER |
| user2 | `DemoUser2!` | USER |
| admin | `DemoAdmin!` | ADMIN |

Іске қосқыш бұл жергілікті демо мәндерін орта айнымалылары ретінде Java процесіне береді.
Өз мәндеріңізді пайдалану үшін PowerShell-де айнымалыларды орнатып, JAR-ды іске қосыңыз:

```powershell
$env:DEMO_USER1_PASSWORD = 'DemoUser1!'
$env:DEMO_USER2_PASSWORD = 'DemoUser2!'
$env:DEMO_ADMIN_PASSWORD = 'DemoAdmin!'
java -jar .\security-site.jar
```

## Браузерде тексеру

1. Кірмей тұрып **Менің жазбаларым** → 401.
2. `user2` болып кіріңіз. **Менің жазбаларым** → 200, №2 жазба. **user1 жазбасы** → 403.
3. **Әкімші бөлімі** → 403. `admin` болып қайта кіргенде осы батырма → 200.
4. Жаңа логин және кемінде 8 таңбалық құпиясөз енгізіңіз → 201 және USER. Құпиясөз ретінде `123` енгізіңіз → 400. Жаңа аккаунтты дұрыс деректермен қайта тіркеңіз → 409.

## PowerShell 5.1 арқылы тексеру

Серверді бірінші терезеде жұмыс істеп тұрған күйде қалдырыңыз. Екінші PowerShell терезесінде осы бумаға кіріңіз:

```powershell
curl.exe -i http://127.0.0.1:8085/api/notes
curl.exe -i -u 'user2:DemoUser2!' http://127.0.0.1:8085/api/notes/1
curl.exe -i -u 'admin:DemoAdmin!' http://127.0.0.1:8085/api/admin
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\Demo.ps1
```

`Demo.ps1` архивтегі жергілікті демо логиндерімен жұмыс істейді. Жинау мен тестке Maven қажет:

```powershell
mvn verify
```

Өзгертілген кодпен серверді қайта іске қосу үшін `mvn verify` шығарған
`target/security-site-1.0.jar` файлын жоғарыдағы үш орта айнымалысымен `java -jar` арқылы ашыңыз.

## Қорғауға арналған файлдар

- `src/main/java/demo/App.java` — BCrypt, рөлдер, рұқсаттар, DTO, иесін тексеру.
- `src/main/resources/application.properties` — Actuator және орта айнымалылары.
- `src/test/java/demo/SecurityTest.java` — SR-1–SR-7 тесттері.
- `docs/access-matrix.md` — қолжетімділік матрицасы.

Кіру тәсілі — HTTP Basic. Браузердегі «Кіру» батырмасы қорғалған `GET /api/me` сұранысын жібереді.
