package br.sd.clima;

import br.sd.clima.OpenMeteoClient.Cidade;
import br.sd.clima.OpenMeteoClient.DiaPrevisao;
import br.sd.clima.OpenMeteoClient.Previsao;
import br.sd.clima.OpenMeteoClient.QualidadeAr;
import br.sd.clima.OpenWeatherMapClient.ClimaOwm;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.TitledBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * Cliente desktop (Swing) da API REST Open-Meteo.
 *
 * Uso:
 *   java -jar ClienteClimaREST-1.0.jar             (interface gráfica)
 *   java -jar ClienteClimaREST-1.0.jar --cli Recife (modo texto)
 *
 * Chave da OpenWeatherMap: campo na tela, -Dowm.key=CHAVE ou variável OWM_API_KEY.
 */
public class ClimaApp extends JFrame {

    private final OpenMeteoClient api = new OpenMeteoClient();
    private final OpenWeatherMapClient owm = new OpenWeatherMapClient();

    private final JTextField campoBusca = new JTextField("Recife", 20);
    private final JButton botaoBuscar = new JButton("Buscar cidade");
    private final DefaultListModel<Cidade> modeloCidades = new DefaultListModel<>();
    private final JList<Cidade> listaCidades = new JList<>(modeloCidades);
    private final JSpinner spinDias = new JSpinner(new SpinnerNumberModel(7, 1, 16, 1));
    private final JButton botaoPrevisao = new JButton("Consultar clima");
    private final JPasswordField campoChave = new JPasswordField(OpenWeatherMapClient.chaveConfigurada(), 18);

    private final JLabel lblCidade = new JLabel("Selecione uma cidade");
    private final JLabel lblTemp = new JLabel("--");
    private final JLabel lblDetalhes = new JLabel(" ");
    private final JLabel lblAr = new JLabel(" ");
    private final JLabel lblOwm = new JLabel(" ");
    private final DefaultTableModel modeloTabela = new DefaultTableModel(
            new Object[]{"Data", "Condição", "Mín (°C)", "Máx (°C)", "Chuva (mm)", "Prob. chuva (%)"}, 0) {
        @Override
        public boolean isCellEditable(int r, int c) { return false; }
    };
    private final JTextArea areaLog = new JTextArea();
    private final JLabel status = new JLabel("Pronto.");

    public ClimaApp() {
        super("Cliente REST - Open-Meteo + OpenWeatherMap (Clima)");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(1000, 680);
        setLocationRelativeTo(null);
        montarTela();
    }

    private void montarTela() {
        // ---------- painel esquerdo: busca de cidades
        JPanel topoBusca = new JPanel(new BorderLayout(5, 5));
        topoBusca.add(campoBusca, BorderLayout.CENTER);
        topoBusca.add(botaoBuscar, BorderLayout.EAST);

        listaCidades.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        JPanel linhaPrevisao = new JPanel(new FlowLayout(FlowLayout.LEFT));
        linhaPrevisao.add(new JLabel("Dias de previsão:"));
        linhaPrevisao.add(spinDias);
        linhaPrevisao.add(botaoPrevisao);
        JPanel linhaChave = new JPanel(new FlowLayout(FlowLayout.LEFT));
        linhaChave.add(new JLabel("Chave OpenWeatherMap:"));
        linhaChave.add(campoChave);
        campoChave.setToolTipText("API key da OpenWeatherMap (enviada no parâmetro appid)");
        JPanel rodapeBusca = new JPanel(new GridLayout(0, 1));
        rodapeBusca.add(linhaChave);
        rodapeBusca.add(linhaPrevisao);

        JPanel esquerda = new JPanel(new BorderLayout(5, 5));
        esquerda.setBorder(new TitledBorder("1. GET /v1/search (Geocoding)"));
        esquerda.add(topoBusca, BorderLayout.NORTH);
        esquerda.add(new JScrollPane(listaCidades), BorderLayout.CENTER);
        esquerda.add(rodapeBusca, BorderLayout.SOUTH);
        esquerda.setPreferredSize(new Dimension(380, 0));

        // ---------- painel direito: clima atual + previsão
        lblCidade.setFont(lblCidade.getFont().deriveFont(Font.BOLD, 18f));
        lblTemp.setFont(lblTemp.getFont().deriveFont(Font.BOLD, 34f));
        JPanel atual = new JPanel(new GridLayout(0, 1, 2, 2));
        atual.setBorder(new TitledBorder("2. GET /v1/forecast  +  3. GET /v1/air-quality  +  4. GET OpenWeatherMap /data/2.5/weather"));
        atual.add(lblCidade);
        atual.add(lblTemp);
        atual.add(lblDetalhes);
        atual.add(lblAr);
        atual.add(lblOwm);

        JTable tabela = new JTable(modeloTabela);
        tabela.setRowHeight(22);
        JScrollPane scrollTabela = new JScrollPane(tabela);
        scrollTabela.setBorder(new TitledBorder("Previsão diária (GET /v1/forecast)"));

        JPanel direita = new JPanel(new BorderLayout(5, 5));
        direita.add(atual, BorderLayout.NORTH);
        direita.add(scrollTabela, BorderLayout.CENTER);

        // ---------- aba com requisição/resposta brutas
        areaLog.setEditable(false);
        areaLog.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, esquerda, direita);
        JTabbedPane abas = new JTabbedPane();
        abas.addTab("Clima", split);
        abas.addTab("Requisições HTTP (URL + JSON)", new JScrollPane(areaLog));

        status.setBorder(new EmptyBorder(4, 8, 4, 8));
        JPanel raiz = new JPanel(new BorderLayout());
        raiz.setBorder(new EmptyBorder(8, 8, 0, 8));
        raiz.add(abas, BorderLayout.CENTER);
        raiz.add(status, BorderLayout.SOUTH);
        setContentPane(raiz);

        // ---------- eventos
        botaoBuscar.addActionListener(e -> buscarCidades());
        campoBusca.addActionListener(e -> buscarCidades());
        botaoPrevisao.addActionListener(e -> consultarClima());
        listaCidades.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                if (e.getClickCount() == 2) consultarClima();
            }
        });
    }

    private void buscarCidades() {
        String nome = campoBusca.getText().trim();
        if (nome.length() < 2) {
            JOptionPane.showMessageDialog(this, "Digite ao menos 2 caracteres.");
            return;
        }
        executar("Buscando \"" + nome + "\"...", () -> {
            List<Cidade> cidades = api.buscarCidades(nome);
            String log = registro("GET Geocoding");
            SwingUtilities.invokeLater(() -> {
                modeloCidades.clear();
                cidades.forEach(modeloCidades::addElement);
                if (!cidades.isEmpty()) listaCidades.setSelectedIndex(0);
                areaLog.setText(log);
                status.setText(cidades.size() + " cidade(s) encontrada(s). Selecione e clique em \"Consultar clima\".");
            });
        });
    }

    private void consultarClima() {
        Cidade c = listaCidades.getSelectedValue();
        if (c == null) {
            JOptionPane.showMessageDialog(this, "Busque e selecione uma cidade primeiro.");
            return;
        }
        int dias = (Integer) spinDias.getValue();
        String chave = new String(campoChave.getPassword()).trim();
        executar("Consultando clima de " + c.nome() + "...", () -> {
            Previsao p = api.previsao(c.latitude(), c.longitude(), dias);
            String log = registro("GET Open-Meteo Forecast");
            QualidadeAr ar = null;
            String logAr;
            try {
                ar = api.qualidadeAr(c.latitude(), c.longitude());
                logAr = registro("GET Open-Meteo Air Quality");
            } catch (Exception ex) {
                logAr = "GET Open-Meteo Air Quality falhou: " + ex.getMessage() + "\n";
            }
            ClimaOwm co = null;
            String textoOwm;
            String logOwm;
            if (chave.isEmpty()) {
                textoOwm = "OpenWeatherMap: informe a chave da API para comparar.";
                logOwm = "=== GET OpenWeatherMap ===\nNão executada: chave da API não informada.\n";
            } else {
                try {
                    co = owm.climaAtual(c.latitude(), c.longitude(), chave);
                    textoOwm = null;
                } catch (Exception ex) {
                    textoOwm = "OpenWeatherMap: " + ex.getMessage();
                }
                logOwm = owm.getUltimaUrl() == null
                        ? "=== GET OpenWeatherMap ===\nFalhou: " + textoOwm + "\n"
                        : registro("GET OpenWeatherMap Current Weather", owm.getUltimaUrl(), owm.getUltimaResposta());
            }
            final QualidadeAr arFinal = ar;
            final ClimaOwm owmFinal = co;
            final String erroOwm = textoOwm;
            final String logs = log + "\n" + logAr + "\n" + logOwm;
            SwingUtilities.invokeLater(() -> {
                mostrar(c, p, arFinal);
                lblOwm.setText(owmFinal == null ? erroOwm : textoOwm(owmFinal));
                areaLog.setText(logs);
                status.setText("Dados atualizados em " + p.atual().horario().replace('T', ' ')
                        + " (horário local).");
            });
        });
    }

    private void mostrar(Cidade c, Previsao p, QualidadeAr ar) {
        var a = p.atual();
        lblCidade.setText(c.nome() + (c.estado() != null ? ", " + c.estado() : "") + " - " + c.pais());
        lblTemp.setText(String.format(Locale.US, "%.1f °C  —  %s", a.temperatura(),
                OpenMeteoClient.descreverTempo(a.codigoTempo())));
        lblDetalhes.setText(String.format(Locale.US,
                "Sensação: %.1f °C   |   Umidade: %.0f%%   |   Vento: %.1f km/h",
                a.sensacao(), a.umidade(), a.vento()));
        lblAr.setText(ar == null ? "Qualidade do ar: indisponível"
                : String.format(Locale.US, "Qualidade do ar (EAQI): %.0f - %s   |   PM10: %.1f µg/m³   |   PM2.5: %.1f µg/m³",
                ar.indiceEuropeu(), OpenMeteoClient.classificarAr(ar.indiceEuropeu()), ar.pm10(), ar.pm25()));

        modeloTabela.setRowCount(0);
        DateTimeFormatter f = DateTimeFormatter.ofPattern("EEE dd/MM", Locale.forLanguageTag("pt-BR"));
        for (DiaPrevisao d : p.dias()) {
            modeloTabela.addRow(new Object[]{
                    LocalDate.parse(d.data()).format(f),
                    OpenMeteoClient.descreverTempo(d.codigoTempo()),
                    String.format(Locale.US, "%.1f", d.min()),
                    String.format(Locale.US, "%.1f", d.max()),
                    String.format(Locale.US, "%.1f", d.chuvaMm()),
                    Double.isNaN(d.probChuva()) ? "-" : String.format(Locale.US, "%.0f", d.probChuva())});
        }
    }

    private String registro(String titulo) {
        return registro(titulo, api.getUltimaUrl(), api.getUltimaResposta());
    }

    private static String registro(String titulo, String url, String resposta) {
        return "=== " + titulo + " ===\nURL: " + url
                + "\n\nResposta (JSON):\n" + Json.formatar(resposta) + "\n";
    }

    private static String textoOwm(ClimaOwm o) {
        return String.format(Locale.US,
                "OpenWeatherMap (%s): %.1f °C, %s, sensação %.1f °C, umidade %.0f%%, vento %.1f km/h, pressão %.0f hPa",
                o.local(), o.temperatura(), o.descricao(), o.sensacao(), o.umidade(), o.ventoMs() * 3.6, o.pressao());
    }

    private interface Tarefa { void run() throws Exception; }

    /** Executa a chamada de rede fora da thread de interface (EDT). */
    private void executar(String msg, Tarefa t) {
        status.setText(msg);
        botaoBuscar.setEnabled(false);
        botaoPrevisao.setEnabled(false);
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws Exception {
                t.run();
                return null;
            }

            @Override
            protected void done() {
                botaoBuscar.setEnabled(true);
                botaoPrevisao.setEnabled(true);
                try {
                    get();
                } catch (Exception ex) {
                    Throwable causa = ex.getCause() != null ? ex.getCause() : ex;
                    status.setText("Erro: " + causa.getMessage());
                    JOptionPane.showMessageDialog(ClimaApp.this,
                            "Falha ao acessar a API:\n" + causa, "Erro", JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }

    // ------------------------------------------------------------------ modo texto

    private static void modoTexto(String cidade) throws Exception {
        OpenMeteoClient api = new OpenMeteoClient();
        System.out.println("GET " + OpenMeteoClient.URL_GEOCODING + " (cidade = " + cidade + ")");
        List<Cidade> cidades = api.buscarCidades(cidade);
        if (cidades.isEmpty()) {
            System.out.println("Nenhuma cidade encontrada.");
            return;
        }
        cidades.forEach(c -> System.out.println("  - " + c));
        Cidade c = cidades.get(0);

        System.out.println("\nGET " + OpenMeteoClient.URL_PREVISAO + " -> " + c.nome());
        Previsao p = api.previsao(c.latitude(), c.longitude(), 7);
        var a = p.atual();
        System.out.printf(Locale.US, "  Agora (%s): %.1f °C, %s, umidade %.0f%%, vento %.1f km/h%n",
                a.horario(), a.temperatura(), OpenMeteoClient.descreverTempo(a.codigoTempo()),
                a.umidade(), a.vento());
        for (DiaPrevisao d : p.dias()) {
            System.out.printf(Locale.US, "  %s  %-24s  min %5.1f  max %5.1f  chuva %5.1f mm%n",
                    d.data(), OpenMeteoClient.descreverTempo(d.codigoTempo()), d.min(), d.max(), d.chuvaMm());
        }

        System.out.println("\nGET " + OpenMeteoClient.URL_AR + " -> " + c.nome());
        QualidadeAr ar = api.qualidadeAr(c.latitude(), c.longitude());
        System.out.printf(Locale.US, "  EAQI %.0f (%s), PM10 %.1f, PM2.5 %.1f%n",
                ar.indiceEuropeu(), OpenMeteoClient.classificarAr(ar.indiceEuropeu()), ar.pm10(), ar.pm25());

        String chave = OpenWeatherMapClient.chaveConfigurada();
        System.out.println("\nGET " + OpenWeatherMapClient.URL_CLIMA_ATUAL + " -> " + c.nome());
        if (chave.isEmpty()) {
            System.out.println("  (pulada: defina a variável OWM_API_KEY ou use -Dowm.key=CHAVE)");
        } else {
            OpenWeatherMapClient owm = new OpenWeatherMapClient();
            try {
                System.out.println("  " + textoOwm(owm.climaAtual(c.latitude(), c.longitude(), chave)));
            } catch (Exception ex) {
                System.out.println("  Erro: " + ex.getMessage());
            }
        }
    }

    public static void main(String[] args) throws Exception {
        if (args.length > 0 && args[0].equals("--cli")) {
            String cidade = args.length > 1 ? String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length)) : "Recife";
            modoTexto(cidade);
            return;
        }
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
                // usa o look and feel padrão
            }
            new ClimaApp().setVisible(true);
        });
    }
}
