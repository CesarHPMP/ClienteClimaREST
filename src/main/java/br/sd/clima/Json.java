package br.sd.clima;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Parser JSON mínimo (sem dependências externas).
 * Converte o texto em: Map (objeto), List (array), String, Double, Boolean ou null.
 */
public final class Json {

    private final String s;
    private int i;

    private Json(String s) {
        this.s = s;
    }

    public static Object parse(String texto) {
        Json p = new Json(texto);
        p.ws();
        Object v = p.valor();
        p.ws();
        if (p.i != p.s.length()) {
            throw p.erro("conteúdo extra após o JSON");
        }
        return v;
    }

    private Object valor() {
        ws();
        if (i >= s.length()) throw erro("fim inesperado");
        char c = s.charAt(i);
        switch (c) {
            case '{': return objeto();
            case '[': return array();
            case '"': return string();
            case 't': literal("true"); return Boolean.TRUE;
            case 'f': literal("false"); return Boolean.FALSE;
            case 'n': literal("null"); return null;
            default: return numero();
        }
    }

    private Map<String, Object> objeto() {
        Map<String, Object> m = new LinkedHashMap<>();
        i++; // {
        ws();
        if (s.charAt(i) == '}') { i++; return m; }
        while (true) {
            ws();
            String k = string();
            ws();
            esperar(':');
            m.put(k, valor());
            ws();
            char c = s.charAt(i++);
            if (c == '}') return m;
            if (c != ',') throw erro("esperado ',' ou '}'");
        }
    }

    private List<Object> array() {
        List<Object> l = new ArrayList<>();
        i++; // [
        ws();
        if (s.charAt(i) == ']') { i++; return l; }
        while (true) {
            l.add(valor());
            ws();
            char c = s.charAt(i++);
            if (c == ']') return l;
            if (c != ',') throw erro("esperado ',' ou ']'");
        }
    }

    private String string() {
        esperar('"');
        StringBuilder sb = new StringBuilder();
        while (true) {
            char c = s.charAt(i++);
            if (c == '"') return sb.toString();
            if (c == '\\') {
                char e = s.charAt(i++);
                switch (e) {
                    case 'n': sb.append('\n'); break;
                    case 't': sb.append('\t'); break;
                    case 'r': sb.append('\r'); break;
                    case 'b': sb.append('\b'); break;
                    case 'f': sb.append('\f'); break;
                    case 'u':
                        sb.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
                        i += 4;
                        break;
                    default: sb.append(e);
                }
            } else {
                sb.append(c);
            }
        }
    }

    private Double numero() {
        int ini = i;
        while (i < s.length() && "+-0123456789.eE".indexOf(s.charAt(i)) >= 0) i++;
        if (ini == i) throw erro("valor inválido");
        return Double.valueOf(s.substring(ini, i));
    }

    private void literal(String lit) {
        if (!s.startsWith(lit, i)) throw erro("esperado " + lit);
        i += lit.length();
    }

    private void esperar(char c) {
        if (i >= s.length() || s.charAt(i) != c) throw erro("esperado '" + c + "'");
        i++;
    }

    private void ws() {
        while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
    }

    private IllegalArgumentException erro(String msg) {
        return new IllegalArgumentException("JSON inválido na posição " + i + ": " + msg);
    }

    /** Indenta um JSON compacto para exibição. */
    public static String formatar(String json) {
        StringBuilder sb = new StringBuilder();
        int nivel = 0;
        boolean emString = false;
        for (int k = 0; k < json.length(); k++) {
            char c = json.charAt(k);
            if (c == '"' && (k == 0 || json.charAt(k - 1) != '\\')) emString = !emString;
            if (emString) { sb.append(c); continue; }
            switch (c) {
                case '{': case '[':
                    sb.append(c).append('\n').append("  ".repeat(++nivel));
                    break;
                case '}': case ']':
                    sb.append('\n').append("  ".repeat(--nivel)).append(c);
                    break;
                case ',':
                    sb.append(c).append('\n').append("  ".repeat(nivel));
                    break;
                case ':':
                    sb.append(": ");
                    break;
                default:
                    if (!Character.isWhitespace(c)) sb.append(c);
            }
        }
        return sb.toString();
    }
}
