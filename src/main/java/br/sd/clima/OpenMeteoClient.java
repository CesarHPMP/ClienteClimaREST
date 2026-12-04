package br.sd.clima;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Cliente da API REST Open-Meteo (https://open-meteo.com).
 * Todas as chamadas usam o método HTTP GET e retornam representações JSON.
 * O uso não comercial não exige chave de API (autenticação).
 */
public class OpenMeteoClient {

    public static final String URL_GEOCODING = "https://geocoding-api.open-meteo.com/v1/search";
    public static final String URL_PREVISAO = "https://api.open-meteo.com/v1/forecast";
    public static final String URL_AR = "https://air-quality-api.open-meteo.com/v1/air-quality";

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    /** Última URL requisitada e último corpo recebido (exibidos na interface). */
    private volatile String ultimaUrl;
    private volatile String ultimaResposta;

    // ---------------------------------------------------------------- modelos

    public record Cidade(String nome, String estado, String pais, double latitude,
                         double longitude, String fusoHorario, long populacao) {
        @Override
        public String toString() {
            StringBuilder sb = new StringBuilder(nome);
            if (estado != null) sb.append(", ").append(estado);
            if (pais != null) sb.append(" - ").append(pais);
            sb.append(String.format(Locale.US, "  (%.4f, %.4f)", latitude, longitude));
            return sb.toString();
        }
    }

    public record ClimaAtual(String horario, double temperatura, double sensacao,
                             double umidade, double vento, int codigoTempo) {}

    public record DiaPrevisao(String data, int codigoTempo, double max, double min,
                              double chuvaMm, double probChuva) {}

    public record Previsao(ClimaAtual atual, List<DiaPrevisao> dias) {}

    public record QualidadeAr(String horario, double indiceEuropeu, double pm10, double pm25) {}

    // ---------------------------------------------------------------- chamadas GET

    /**
     * GET /v1/search — busca cidades pelo nome (Geocoding API).
     */
    public List<Cidade> buscarCidades(String nome) throws IOException, InterruptedException {
        String url = URL_GEOCODING + "?name=" + enc(nome) + "&count=10&language=pt&format=json";
        Map<String, Object> json = get(url);
        List<Cidade> cidades = new ArrayList<>();
        Object results = json.get("results");
        if (results instanceof List<?> lista) {
            for (Object o : lista) {
                Map<?, ?> m = (Map<?, ?>) o;
                cidades.add(new Cidade(
                        (String) m.get("name"),
                        (String) m.get("admin1"),
                        (String) m.get("country"),
                        num(m.get("latitude")),
                        num(m.get("longitude")),
                        (String) m.get("timezone"),
                        (long) num(m.get("population"))));
            }
        }
        return cidades;
    }

    /**
     * GET /v1/forecast — condições atuais e previsão diária (Forecast API).
     */
    public Previsao previsao(double lat, double lon, int dias) throws IOException, InterruptedException {
        String url = URL_PREVISAO
                + "?latitude=" + fmt(lat) + "&longitude=" + fmt(lon)
                + "&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m"
                + "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_sum,precipitation_probability_max"
                + "&timezone=auto&forecast_days=" + dias;
        Map<String, Object> json = get(url);

        Map<?, ?> c = (Map<?, ?>) json.get("current");
        ClimaAtual atual = new ClimaAtual(
                (String) c.get("time"),
                num(c.get("temperature_2m")),
                num(c.get("apparent_temperature")),
                num(c.get("relative_humidity_2m")),
                num(c.get("wind_speed_10m")),
                (int) num(c.get("weather_code")));

        Map<?, ?> d = (Map<?, ?>) json.get("daily");
        List<?> datas = (List<?>) d.get("time");
        List<DiaPrevisao> lista = new ArrayList<>();
        for (int k = 0; k < datas.size(); k++) {
            lista.add(new DiaPrevisao(
                    (String) datas.get(k),
                    (int) num(((List<?>) d.get("weather_code")).get(k)),
                    num(((List<?>) d.get("temperature_2m_max")).get(k)),
                    num(((List<?>) d.get("temperature_2m_min")).get(k)),
                    num(((List<?>) d.get("precipitation_sum")).get(k)),
                    num(((List<?>) d.get("precipitation_probability_max")).get(k))));
        }
        return new Previsao(atual, lista);
    }

    /**
     * GET /v1/air-quality — qualidade do ar atual (Air Quality API).
     */
    public QualidadeAr qualidadeAr(double lat, double lon) throws IOException, InterruptedException {
        String url = URL_AR
                + "?latitude=" + fmt(lat) + "&longitude=" + fmt(lon)
                + "&current=european_aqi,pm10,pm2_5&timezone=auto";
        Map<String, Object> json = get(url);
        Map<?, ?> c = (Map<?, ?>) json.get("current");
        return new QualidadeAr((String) c.get("time"),
                num(c.get("european_aqi")), num(c.get("pm10")), num(c.get("pm2_5")));
    }

    // ---------------------------------------------------------------- HTTP

    @SuppressWarnings("unchecked")
    private Map<String, Object> get(String url) throws IOException, InterruptedException {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .GET()
                .header("Accept", "application/json")
                .timeout(Duration.ofSeconds(15))
                .build();
        HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        ultimaUrl = url;
        ultimaResposta = resp.body();
        Object json = Json.parse(resp.body());
        if (resp.statusCode() != 200) {
            String motivo = (json instanceof Map<?, ?> m && m.get("reason") != null)
                    ? (String) m.get("reason") : resp.body();
            throw new IOException("HTTP " + resp.statusCode() + ": " + motivo);
        }
        return (Map<String, Object>) json;
    }

    public String getUltimaUrl() { return ultimaUrl; }

    public String getUltimaResposta() { return ultimaResposta; }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private static String fmt(double v) {
        return String.format(Locale.US, "%.4f", v);
    }

    private static double num(Object o) {
        return o instanceof Number n ? n.doubleValue() : Double.NaN;
    }

    /** Descrição em português dos códigos de tempo WMO usados pela API. */
    public static String descreverTempo(int codigo) {
        return switch (codigo) {
            case 0 -> "Céu limpo";
            case 1 -> "Predominantemente limpo";
            case 2 -> "Parcialmente nublado";
            case 3 -> "Nublado";
            case 45, 48 -> "Nevoeiro";
            case 51, 53, 55 -> "Garoa";
            case 56, 57 -> "Garoa congelante";
            case 61 -> "Chuva fraca";
            case 63 -> "Chuva moderada";
            case 65 -> "Chuva forte";
            case 66, 67 -> "Chuva congelante";
            case 71, 73, 75, 77 -> "Neve";
            case 80, 81, 82 -> "Pancadas de chuva";
            case 85, 86 -> "Pancadas de neve";
            case 95 -> "Trovoada";
            case 96, 99 -> "Trovoada com granizo";
            default -> "Código " + codigo;
        };
    }

    /** Classificação do índice europeu de qualidade do ar (EAQI). */
    public static String classificarAr(double eaqi) {
        if (Double.isNaN(eaqi)) return "sem dados";
        if (eaqi <= 20) return "Boa";
        if (eaqi <= 40) return "Razoável";
        if (eaqi <= 60) return "Moderada";
        if (eaqi <= 80) return "Ruim";
        if (eaqi <= 100) return "Muito ruim";
        return "Extremamente ruim";
    }
}
