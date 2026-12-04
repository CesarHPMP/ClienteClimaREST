# Cliente REST: Open-Meteo (clima)

Trabalho de Sistemas Distribuídos: aplicação cliente **desktop (Java Swing)** que consome a API REST pública **Open-Meteo** (https://open-meteo.com) com requisições **HTTP GET**.

O usuário digita o nome de uma cidade e a aplicação:

1. busca as cidades com esse nome (**Geocoding API**);
2. mostra o tempo atual e a previsão para 1 a 16 dias (**Forecast API**);
3. mostra a qualidade do ar atual (**Air Quality API**).

A aba **"Requisições HTTP (URL + JSON)"** mostra a URL exata de cada chamada e o JSON que a API devolveu.

---

## 1. Descrição geral da API REST

A **Open-Meteo** é um serviço web aberto de dados meteorológicos. Ela junta modelos numéricos de previsão de vários serviços nacionais de meteorologia (DWD, NOAA, ECMWF, Météo-France etc.). O serviço segue o estilo arquitetural REST:

| Princípio REST | Como aparece na Open-Meteo |
|---|---|
| **Recursos identificados por URI** | Cada recurso tem seu endpoint: `/v1/search` (localidades), `/v1/forecast` (previsão), `/v1/air-quality` (qualidade do ar). |
| **Interface uniforme (métodos HTTP)** | Todas as consultas são de leitura e usam **GET**. Os parâmetros vão na *query string*. |
| **Representações** | O recurso volta representado em **JSON** (`Content-Type: application/json`). Também há CSV e XLSX (`&format=csv`). |
| **Sem estado (stateless)** | Cada requisição traz tudo o que é necessário (coordenadas, variáveis, fuso). O servidor não guarda sessão. |
| **Cacheável** | As respostas são dados públicos, idênticos para os mesmos parâmetros, e podem ficar em cache. |
| **Códigos de status HTTP** | `200 OK` em caso de sucesso. `400 Bad Request` com corpo `{"error": true, "reason": "..."}` quando há parâmetro inválido. `429` quando o limite de uso é excedido. |

**Autenticação:** o uso **não comercial** é gratuito e **não exige chave de API** nem cadastro. O limite é de cerca de 10.000 chamadas por dia, 5.000 por hora e 600 por minuto. Para uso comercial a Open-Meteo vende um plano com chave: a chave vai no parâmetro de consulta `&apikey=SUA_CHAVE` e as URLs passam a usar o prefixo `customer-` (por exemplo `https://customer-api.open-meteo.com/v1/forecast?...&apikey=...`). Este cliente usa o plano gratuito, então **nenhuma chave é enviada**. Todo o tráfego passa por HTTPS.

Documentação oficial: https://open-meteo.com/en/docs

---

## 2. Chamadas do cliente à API

Todas as chamadas estão na classe `br.sd.clima.OpenMeteoClient`. Ela usa `java.net.http.HttpClient` (JDK 11+) e envia o cabeçalho `Accept: application/json`. O JSON é interpretado por um parser próprio (`Json.java`), então o projeto **não tem dependências externas**.

### 2.1 Buscar cidades: `GET /v1/search` (Geocoding API)

- **Método Java:** `buscarCidades(String nome)`
- **URL do recurso:** `https://geocoding-api.open-meteo.com/v1/search`
- **Autenticação:** nenhuma (sem chave)
- **Parâmetros usados:**

| Parâmetro | Exemplo | Significado |
|---|---|---|
| `name` | `Recife` | Nome a buscar (codificado em URL) |
| `count` | `10` | Número máximo de resultados |
| `language` | `pt` | Idioma dos nomes retornados |
| `format` | `json` | Formato da representação |

**Exemplo de requisição:**

```
GET https://geocoding-api.open-meteo.com/v1/search?name=Recife&count=10&language=pt&format=json
Accept: application/json
```

**Exemplo de representação (resposta `200 OK`, resumida):**

```json
{
  "results": [
    {
      "id": 3390760,
      "name": "Recife",
      "latitude": -8.05389,
      "longitude": -34.88111,
      "elevation": 8.0,
      "feature_code": "PPLA",
      "country_code": "BR",
      "timezone": "America/Recife",
      "population": 1653461,
      "country": "Brasil",
      "admin1": "Pernambuco",
      "admin2": "Recife"
    }
  ],
  "generationtime_ms": 0.21
}
```

O cliente usa `name`, `admin1` (estado), `country`, `latitude`, `longitude`, `timezone` e `population`. Se nada for encontrado, a resposta não tem a chave `results`.

### 2.2 Tempo atual e previsão diária: `GET /v1/forecast` (Forecast API)

- **Método Java:** `previsao(double lat, double lon, int dias)`
- **URL do recurso:** `https://api.open-meteo.com/v1/forecast`
- **Autenticação:** nenhuma (sem chave)
- **Parâmetros usados:**

| Parâmetro | Valor enviado | Significado |
|---|---|---|
| `latitude`, `longitude` | coordenadas da cidade escolhida | Local da previsão |
| `current` | `temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m` | Variáveis das condições atuais |
| `daily` | `weather_code,temperature_2m_max,temperature_2m_min,precipitation_sum,precipitation_probability_max` | Variáveis agregadas por dia |
| `timezone` | `auto` | Datas e horas no fuso local do ponto |
| `forecast_days` | `1` a `16` (padrão 7) | Número de dias de previsão |

**Exemplo de requisição:**

```
GET https://api.open-meteo.com/v1/forecast?latitude=-8.0539&longitude=-34.8811&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_sum,precipitation_probability_max&timezone=auto&forecast_days=3
```

**Exemplo de representação (resposta `200 OK`):**

```json
{
  "latitude": -8.049209,
  "longitude": -34.923065,
  "utc_offset_seconds": -10800,
  "timezone": "America/Recife",
  "timezone_abbreviation": "GMT-3",
  "elevation": 6.0,
  "current_units": {
    "time": "iso8601", "interval": "seconds",
    "temperature_2m": "°C", "relative_humidity_2m": "%",
    "apparent_temperature": "°C", "weather_code": "wmo code",
    "wind_speed_10m": "km/h"
  },
  "current": {
    "time": "2026-12-04T18:15",
    "interval": 900,
    "temperature_2m": 27.8,
    "relative_humidity_2m": 74,
    "apparent_temperature": 31.0,
    "weather_code": 51,
    "wind_speed_10m": 14.2
  },
  "daily_units": {
    "time": "iso8601", "weather_code": "wmo code",
    "temperature_2m_max": "°C", "temperature_2m_min": "°C",
    "precipitation_sum": "mm", "precipitation_probability_max": "%"
  },
  "daily": {
    "time": ["2026-12-04", "2026-12-05", "2026-12-06"],
    "weather_code": [51, 51, 53],
    "temperature_2m_max": [30.9, 29.8, 29.7],
    "temperature_2m_min": [26.2, 25.6, 24.0],
    "precipitation_sum": [0.80, 3.00, 4.30],
    "precipitation_probability_max": [31, 82, 76]
  }
}
```

No objeto `daily`, cada variável é um **array paralelo** ao array `time`: o índice *k* de todos os arrays corresponde ao mesmo dia. O campo `weather_code` segue a tabela **WMO**, que o cliente traduz para português (0 = céu limpo, 3 = nublado, 51–55 = garoa, 61–65 = chuva, 80–82 = pancadas, 95 = trovoada etc.).

**Exemplo de erro (`400 Bad Request`)**, com `latitude=200`:

```json
{ "error": true, "reason": "Latitude must be in range of -90 to 90°. Given: 200.0." }
```

O cliente lê o campo `reason` e mostra a mensagem ao usuário.

### 2.3 Qualidade do ar: `GET /v1/air-quality` (Air Quality API)

- **Método Java:** `qualidadeAr(double lat, double lon)`
- **URL do recurso:** `https://air-quality-api.open-meteo.com/v1/air-quality`
- **Autenticação:** nenhuma (sem chave)
- **Parâmetros usados:** `latitude`, `longitude`, `current=european_aqi,pm10,pm2_5`, `timezone=auto`

**Exemplo de requisição:**

```
GET https://air-quality-api.open-meteo.com/v1/air-quality?latitude=-8.0539&longitude=-34.8811&current=european_aqi,pm10,pm2_5&timezone=auto
```

**Exemplo de representação (resposta `200 OK`):**

```json
{
  "latitude": -8.099998,
  "longitude": -34.899994,
  "utc_offset_seconds": -10800,
  "timezone": "America/Recife",
  "timezone_abbreviation": "GMT-3",
  "elevation": 3.0,
  "current_units": {
    "time": "iso8601", "interval": "seconds",
    "european_aqi": "EAQI", "pm10": "μg/m³", "pm2_5": "μg/m³"
  },
  "current": {
    "time": "2026-12-04T18:00",
    "interval": 3600,
    "european_aqi": 32,
    "pm10": 17.8,
    "pm2_5": 10.8
  }
}
```

O cliente classifica o índice europeu (EAQI) assim: 0–20 Boa, 20–40 Razoável, 40–60 Moderada, 60–80 Ruim, 80–100 Muito ruim, acima de 100 Extremamente ruim.

---

## 3. Estrutura do projeto

```
ClienteClimaREST/
├── pom.xml                          # projeto Maven (abre direto no NetBeans)
├── dist/ClienteClimaREST.jar        # jar executável pronto
└── src/main/java/br/sd/clima/
    ├── ClimaApp.java                # interface gráfica Swing + modo texto (main)
    ├── OpenMeteoClient.java         # chamadas GET à API REST e modelos (records)
    └── Json.java                    # parser JSON mínimo, sem dependências
```

Requisitos: **JDK 17 ou superior** e acesso à internet.

---

## 4. Teste operacional (execução do cliente)

### 4.1 Executar o jar pronto

```bash
java -jar dist/ClienteClimaREST.jar
```

(No Windows também dá para dar dois cliques no arquivo `.jar`.)

### 4.2 Abrir e executar no NetBeans

1. Clone o repositório: `git clone https://github.com/CesarHPMP/ClienteClimaREST.git`. Pelo NetBeans: *Team → Git → Clone*.
2. *File → Open Project* e selecione a pasta `ClienteClimaREST`. O NetBeans reconhece o `pom.xml` como projeto Maven.
3. *Run → Run Project* (F6). A classe principal `br.sd.clima.ClimaApp` já está configurada.
4. *Run → Clean and Build Project* (Shift+F11) gera `target/ClienteClimaREST-1.0.jar`, que é executável com `java -jar target/ClienteClimaREST-1.0.jar`.

Sem NetBeans, com Maven instalado: `mvn package` e depois `java -jar target/ClienteClimaREST-1.0.jar`.

### 4.3 Roteiro de teste na interface gráfica

| Passo | Ação | Resultado esperado |
|---|---|---|
| 1 | Abrir a aplicação | Janela "Cliente REST - Open-Meteo (Clima)" com o campo de busca preenchido com "Recife". |
| 2 | Clicar em **Buscar cidade** (ou Enter) | A lista mostra as cidades encontradas, por exemplo "Recife, Pernambuco - Brasil (-8.0539, -34.8811)". A barra de status mostra "N cidade(s) encontrada(s)". |
| 3 | Abrir a aba **Requisições HTTP** | Aparecem a URL `https://geocoding-api.open-meteo.com/v1/search?name=Recife...` e o JSON da resposta. |
| 4 | Voltar à aba **Clima**, escolher a cidade e clicar em **Consultar clima** (ou dar dois cliques na cidade) | Aparecem a temperatura atual, a condição do tempo, a sensação térmica, a umidade, o vento, a qualidade do ar e uma tabela com a previsão de 7 dias. |
| 5 | Mudar **Dias de previsão** para 14 e consultar de novo | A tabela passa a ter 14 linhas. |
| 6 | Abrir a aba **Requisições HTTP** | Aparecem as URLs e os JSONs das chamadas `/v1/forecast` e `/v1/air-quality`. |
| 7 | Buscar um nome inexistente (por exemplo "xyzxyzxyz") | A lista fica vazia e o status mostra "0 cidade(s) encontrada(s)". |
| 8 | Desligar a internet e buscar | Uma janela de erro mostra a falha de conexão e a aplicação continua funcionando. |

### 4.4 Teste em modo texto (sem interface gráfica)

```bash
java -jar dist/ClienteClimaREST.jar --cli São Paulo
```

Exemplo de saída real:

```
GET https://geocoding-api.open-meteo.com/v1/search (cidade = São Paulo)
  - São Paulo, São Paulo - Brasil  (-23.5475, -46.6361)
  - São Paulo, Concelho do Sal - Cabo Verde  (16.6025, -22.9031)
  ...

GET https://api.open-meteo.com/v1/forecast -> São Paulo
  Agora (2026-12-04T18:00): 19.4 °C, Nublado, umidade 80%, vento 11.5 km/h
  2026-12-04  Garoa                     min  15.1  max  22.1  chuva   0.2 mm
  2026-12-05  Pancadas de chuva         min  15.9  max  20.3  chuva   9.0 mm
  2026-12-06  Trovoada                  min  16.4  max  22.0  chuva  39.4 mm
  ...

GET https://air-quality-api.open-meteo.com/v1/air-quality -> São Paulo
  EAQI 33 (Razoável), PM10 14.1, PM2.5 11.1
```

### 4.5 Conferir a API direto (opcional)

Para comparar com o que o cliente mostra, abra no navegador ou chame com `curl`:

```bash
curl "https://geocoding-api.open-meteo.com/v1/search?name=Recife&count=1&language=pt"
curl "https://api.open-meteo.com/v1/forecast?latitude=-8.05&longitude=-34.88&current=temperature_2m&timezone=auto"
```
