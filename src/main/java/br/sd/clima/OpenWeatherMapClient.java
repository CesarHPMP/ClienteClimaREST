package br.sd.clima;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Cliente da API REST OpenWeatherMap - Current Weather Data
 * (https://openweathermap.org/current).
 *
 * A autenticação é feita por chave de API (API key), enviada no parâmetro
 * de consulta {@code appid} de cada requisição GET.
 */
public class OpenWeatherMapClient {

    public static final String URL_CLIMA_ATUAL = "https://api.openweathermap.org/data/2.5/weather";

    /** Variável de ambiente e propriedade de sistema de onde a chave pode ser lida. */
    public static final String VAR_AMBIENTE = "OWM_API_KEY";
    public static final String PROPRIEDADE = "owm.key";

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private volatile String ultimaUrl;
    private volatile String ultimaResposta;

    public record ClimaOwm(String local, String pais, String descricao, double temperatura,
                           double sensacao, double minima, double maxima, double umidade,
                           double pressao, double ventoMs, double nuvens, long dt) {}

    /** Lê a chave de -Dowm.key=... ou da variável de ambiente OWM_API_KEY. */
    public static String chaveConfigurada() {
        String k = System.getProperty(PROPRIEDADE);
        if (k == null || k.isBlank()) k = System.getenv(VAR_AMBIENTE);
        return k == null ? "" : k.trim();
    }

    /**
     * GET /data/2.5/weather: tempo atual por coordenadas geográficas.
     */
    public ClimaOwm climaAtual(double lat, double lon, String chave) throws IOException, InterruptedException {
        if (chave == null || chave.isBlank()) {
            throw new IOException("Chave da API OpenWeatherMap não informada.");
        }
        String url = URL_CLIMA_ATUAL
                + "?lat=" + fmt(lat) + "&lon=" + fmt(lon)
                + "&units=metric&lang=pt_br"
                + "&appid=" + URLEncoder.encode(chave.trim(), StandardCharsets.UTF_8);

        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .GET()
                .header("Accept", "application/json")
                .timeout(Duration.ofSeconds(15))
                .build();
        HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        ultimaUrl = ocultarChave(url);
        ultimaResposta = resp.body();

        Object json = Json.parse(resp.body());
        if (resp.statusCode() != 200) {
            String msg = (json instanceof Map<?, ?> m && m.get("message") != null)
                    ? (String) m.get("message") : resp.body();
            throw new IOException("OpenWeatherMap HTTP " + resp.statusCode() + ": " + msg);
        }

        Map<?, ?> m = (Map<?, ?>) json;
        Map<?, ?> main = (Map<?, ?>) m.get("main");
        Map<?, ?> wind = (Map<?, ?>) m.get("wind");
        Map<?, ?> clouds = (Map<?, ?>) m.get("clouds");
        Map<?, ?> sys = (Map<?, ?>) m.get("sys");
        String descricao = "";
        if (m.get("weather") instanceof List<?> w && !w.isEmpty()) {
            descricao = (String) ((Map<?, ?>) w.get(0)).get("description");
        }
        return new ClimaOwm(
                (String) m.get("name"),
                sys != null ? (String) sys.get("country") : null,
                capitalizar(descricao),
                num(main.get("temp")),
                num(main.get("feels_like")),
                num(main.get("temp_min")),
                num(main.get("temp_max")),
                num(main.get("humidity")),
                num(main.get("pressure")),
                wind != null ? num(wind.get("speed")) : Double.NaN,
                clouds != null ? num(clouds.get("all")) : Double.NaN,
                (long) num(m.get("dt")));
    }

    /** URL da última chamada, com a chave mascarada (para exibir sem vazar a chave). */
    public String getUltimaUrl() { return ultimaUrl; }

    public String getUltimaResposta() { return ultimaResposta; }

    static String ocultarChave(String url) {
        return url.replaceAll("appid=[^&]*", "appid=****");
    }

    private static String capitalizar(String s) {
        return s == null || s.isEmpty() ? "" : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static String fmt(double v) {
        return String.format(Locale.US, "%.4f", v);
    }

    private static double num(Object o) {
        return o instanceof Number n ? n.doubleValue() : Double.NaN;
    }
}
