Data Aggregator
Сервис на Java 26 и Spring Boot периодически запрашивает данные у внешних API, преобразует ответы в записи единого формата и сохраняет их в JSON или CSV. Через REST API можно запустить и остановить опрос, проверить его состояние и прочитать сохранённые данные.
Быстрый запуск
Нужны JDK 26 и доступ к интернету для загрузки зависимостей и опроса внешних API. Gradle Wrapper входит в проект. Все команды ниже выполняются из корня проекта в PowerShell.

В первом терминале соберите проект и запустите сервер.
.\gradlew.bat clean build
.\gradlew.bat bootRun
Оставьте первый терминал открытым. Во втором задайте адрес сервиса и запустите опрос с настройками из src/main/resources/application.yml.
$base = "http://localhost:8080"
Invoke-RestMethod -Method Post -Uri "$base/polling/start" -ContentType "application/json" -Body '{}'
Invoke-RestMethod -Uri "$base/polling/status"
После первых ответов API прочитайте данные, затем остановите опрос.
Invoke-RestMethod -Uri "$base/data" | ConvertTo-Json -Depth 10
Invoke-RestMethod -Method Post -Uri "$base/polling/stop"
Invoke-RestMethod -Uri "$base/polling/status"
После остановки поле running должно стать false. Сервер продолжает работать. Для завершения приложения нажмите Ctrl+C в первом терминале.
Управление опросом
Метод	Путь	Действие
POST	/polling/start	Запустить фоновый опрос
GET	/polling/status	Получить running, список источников apis, число потоков n и интервал t
POST	/polling/stop	Остановить опрос и дождаться завершения текущей работы
GET	/data	Прочитать сохранённые записи без обращения к внешним API
GET	/data?source=wikipedia	Отфильтровать записи по источнику
Параметры POST /polling/start
Отсутствующие параметры берутся из раздела app в application.yml. Пустой объект {} запускает опрос с настройками по умолчанию.
Поле	Назначение	По умолчанию
apis	Непустой список источников	openvan, wikipedia, osrm
n	Максимальное число одновременно работающих потоков опроса, больше нуля	3
t	Пауза в секундах после завершения задачи, от нуля	10
format	Формат хранения, json или csv	json
file	Путь к файлу на машине сервера	data.json
mode	create очищает файл один раз при запуске, append сохраняет прежние записи	append
sources	Для каждого источника задаётся список наборов параметров	Из конфигурации
Источники
Имя	Данные	Параметры одного запроса
openvan	OpenVan — цены на топливо	country — код страны, например ru
wikipedia	Wikipedia — результаты поиска статей	query — непустая строка поиска
osrm	OSRM — автомобильные маршруты	startLongitude, startLatitude, endLongitude, endLatitude
Источник данных о ценах на топливо — OpenVan, лицензия CC BY 4.0.
Демонстрация параллельного опроса
Завершите предыдущий опрос. В примере ниже create перезапишет demo-stage2.csv. Для сохранения предыдущих данных используйте append.
$base = "http://localhost:8080"
$body = @{
apis = @("wikipedia")
n = 2
t = 5
format = "csv"
file = "demo-stage2.csv"
mode = "create"
sources = @{
wikipedia = @(
@{ query = "Казанский собор" }
@{ query = "Эрмитаж" }
@{ query = "Эрмитаж" }
)
}
} | ConvertTo-Json -Depth 10

Invoke-RestMethod -Method Post -Uri "$base/polling/start" -ContentType "application/json; charset=utf-8" -Body ([System.Text.Encoding]::UTF8.GetBytes($body))
Invoke-RestMethod -Uri "$base/polling/status"
Дождитесь двух циклов опроса. Проверьте журнал и прочитайте сохранённые записи.
Invoke-RestMethod -Method Post -Uri "$base/polling/stop"
Get-Content .\logs\polling.log -Encoding UTF8 -Tail 25
Invoke-RestMethod -Uri "$base/data?source=wikipedia" | ConvertTo-Json -Depth 10
Import-Csv .\demo-stage2.csv -Encoding UTF8 | Group-Object source
При t = 5 планировщик создаёт две задачи. Для «Эрмитажа» задано два одинаковых набора параметров, поэтому выполняется одна цепочка запросов. Сравните время [END] и следующего [START] для одного поискового запроса. Между ними должно пройти не менее пяти секунд. При занятых потоках ожидание может быть дольше.
Одинаковые запросы и нулевой интервал
Условия для двух одинаковых наборов одного источника	Поведение
t > 0	Одна периодическая задача. Порядок ключей в наборе параметров не влияет на сравнение
t = 0, n = 2	Две самостоятельные задачи могут выполняться одновременно
t = 0, n = 1	Обе задачи остаются в очереди на выполнение и работают по очереди
При положительном интервале используется scheduleWithFixedDelay. При нулевом интервале каждая задача после завершения снова ставится в очередь без заданной паузы. Пропущенное поле t означает интервал из конфигурации. Повторные результаты последующих циклов сохраняются в файл.

Для проверки t = 0 используйте тесты планировщика с подменой сетевых вызовов. Это позволяет проверить параллельный старт без непрерывных запросов к публичным API.
.\gradlew.bat test --tests "aggregator.service.SchedulerServiceTest" --rerun-tasks
Проверка ошибок
Параметры проверяются до запуска задач и обращения к внешним API. При остановленном опросе выполните запрос с недопустимым числом потоков. Ожидается HTTP 400.
try {
Invoke-RestMethod -Method Post -Uri "$base/polling/start" -ContentType "application/json" -Body '{"n":0}'
} catch {
[int]$_.Exception.Response.StatusCode
$_.ErrorDetails.Message
}
Для проверки HTTP 409 во время активного опроса повторно отправьте запрос на запуск с телом {}. Первый опрос продолжит работу. Завершите его через POST /polling/stop.
Устройство приложения
Компонент	Ответственность
Application, AppConfig, AppProperties	Запуск Spring Boot, создание зависимостей и загрузка настроек
PollingController, GlobalExceptionHandler	Приём HTTP-запросов и формирование ответов при ошибках
PollingService	Подстановка настроек по умолчанию, проверка параметров, чтение данных
SchedulerService	Управление пулом потоков, повторными запусками и остановкой
DataAggregator, SourceRegistry	Выбор источника и получение записей для одного набора параметров
HttpService, JsonResponseParser	Отправка HTTP-запросов и проверка структуры ответов
OpenVanSource, WikipediaSource, OsrmSource	Проверка параметров источника, построение URL и преобразование ответа
StorageRegistry, JsonStorage, CsvStorage	Выбор формата, чтение и запись файлов
Каждая запись AggregatedRecord содержит источник source, категорию category, название title, время получения fetchedAt и характеристики attributes. В JSON характеристики хранятся как вложенный объект, в CSV — как JSON-текст в одной ячейке. Кодировка файлов — UTF-8.

Методы чтения и записи синхронизированы на экземпляре хранилища. Потоки одного приложения, использующие этот экземпляр, обращаются к файлу по очереди. При добавлении данных в JSON блокировка охватывает чтение старого массива и запись обновлённого.
Тесты и покрытие
.\gradlew.bat clean build
Start-Process .\build\reports\tests\test\index.html
Start-Process .\build\reports\jacoco\test\html\index.html
Первый отчёт показывает результаты тестов JUnit, второй — покрытие JaCoCo. Порог проверки Gradle составляет 70% по строкам. В строке Total вычтите из Lines соседнее значение Missed и разделите разность на Lines. Умножьте результат на 100 для получения процента покрытия строк. Столбец Cov. рядом с Missed Instructions показывает покрытие инструкций JVM.