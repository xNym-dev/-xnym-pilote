package fr.xnym.pilote.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Petit lecteur / écrivain JSON sans dépendance (le cœur du mod reste testable hors Minecraft). */
public final class Json {
    private Json() {}

    public static Object lire(String s) {
        Lecteur p = new Lecteur(s);
        p.blancs();
        Object o = p.valeur();
        p.blancs();
        if (p.i != s.length()) throw p.erreur("fin attendue");
        return o;
    }

    private static final class Lecteur {
        final String s;
        int i;

        Lecteur(String s) { this.s = s; }

        IllegalArgumentException erreur(String m) {
            return new IllegalArgumentException("JSON invalide (" + m + ") à la position " + i);
        }

        void blancs() {
            while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
        }

        char car() {
            if (i >= s.length()) throw erreur("fin inattendue");
            return s.charAt(i);
        }

        Object valeur() {
            blancs();
            char c = car();
            switch (c) {
                case '{': {
                    i++;
                    Map<String, Object> m = new LinkedHashMap<>();
                    blancs();
                    if (car() == '}') { i++; return m; }
                    while (true) {
                        blancs();
                        if (car() != '"') throw erreur("clé attendue");
                        String k = chaine();
                        blancs();
                        if (car() != ':') throw erreur("':' attendu");
                        i++;
                        m.put(k, valeur());
                        blancs();
                        char d = car();
                        i++;
                        if (d == '}') return m;
                        if (d != ',') throw erreur("',' attendu");
                    }
                }
                case '[': {
                    i++;
                    List<Object> l = new ArrayList<>();
                    blancs();
                    if (car() == ']') { i++; return l; }
                    while (true) {
                        l.add(valeur());
                        blancs();
                        char d = car();
                        i++;
                        if (d == ']') return l;
                        if (d != ',') throw erreur("',' attendu");
                    }
                }
                case '"':
                    return chaine();
                case 't':
                    mot("true");
                    return Boolean.TRUE;
                case 'f':
                    mot("false");
                    return Boolean.FALSE;
                case 'n':
                    mot("null");
                    return null;
                default:
                    return nombre();
            }
        }

        void mot(String w) {
            if (!s.startsWith(w, i)) throw erreur(w + " attendu");
            i += w.length();
        }

        Double nombre() {
            int d = i;
            while (i < s.length() && "+-0123456789.eE".indexOf(s.charAt(i)) >= 0) i++;
            if (d == i) throw erreur("valeur attendue");
            try {
                return Double.parseDouble(s.substring(d, i));
            } catch (NumberFormatException e) {
                throw erreur("nombre");
            }
        }

        String chaine() {
            i++;
            StringBuilder b = new StringBuilder();
            while (true) {
                char c = car();
                i++;
                if (c == '"') return b.toString();
                if (c == '\\') {
                    char e = car();
                    i++;
                    switch (e) {
                        case 'n': b.append('\n'); break;
                        case 't': b.append('\t'); break;
                        case 'r': b.append('\r'); break;
                        case 'b': b.append('\b'); break;
                        case 'f': b.append('\f'); break;
                        case 'u':
                            if (i + 4 > s.length()) throw erreur("\\u incomplet");
                            b.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
                            i += 4;
                            break;
                        default: b.append(e);
                    }
                } else {
                    b.append(c);
                }
            }
        }
    }

    public static String ecrire(Object o) {
        StringBuilder b = new StringBuilder();
        ecrire(b, o, 0);
        b.append('\n');
        return b.toString();
    }

    private static void retour(StringBuilder b, int n) {
        b.append('\n');
        for (int k = 0; k < n; k++) b.append("  ");
    }

    private static void ecrire(StringBuilder b, Object o, int n) {
        if (o == null) {
            b.append("null");
        } else if (o instanceof String s) {
            chaine(b, s);
        } else if (o instanceof Boolean) {
            b.append(o);
        } else if (o instanceof Number num) {
            double d = num.doubleValue();
            if (Double.isNaN(d) || Double.isInfinite(d)) d = 0;
            if (d == Math.rint(d) && Math.abs(d) < 1e15) b.append((long) d);
            else b.append(d);
        } else if (o instanceof Map<?, ?> m) {
            b.append('{');
            boolean premier = true;
            for (Map.Entry<?, ?> e : m.entrySet()) {
                if (!premier) b.append(',');
                premier = false;
                retour(b, n + 1);
                chaine(b, String.valueOf(e.getKey()));
                b.append(": ");
                ecrire(b, e.getValue(), n + 1);
            }
            if (!m.isEmpty()) retour(b, n);
            b.append('}');
        } else if (o instanceof List<?> l) {
            b.append('[');
            boolean premier = true;
            for (Object x : l) {
                if (!premier) b.append(',');
                premier = false;
                retour(b, n + 1);
                ecrire(b, x, n + 1);
            }
            if (!l.isEmpty()) retour(b, n);
            b.append(']');
        } else {
            chaine(b, o.toString());
        }
    }

    private static void chaine(StringBuilder b, String s) {
        b.append('"');
        for (int k = 0; k < s.length(); k++) {
            char c = s.charAt(k);
            switch (c) {
                case '"': b.append("\\\""); break;
                case '\\': b.append("\\\\"); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                case '\t': b.append("\\t"); break;
                default:
                    if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
                    else b.append(c);
            }
        }
        b.append('"');
    }

    // ── aides de lecture ──
    public static double nombre(Map<?, ?> m, String k, double defaut) {
        Object o = m.get(k);
        return o instanceof Number n ? n.doubleValue() : defaut;
    }

    public static boolean booleen(Map<?, ?> m, String k, boolean defaut) {
        Object o = m.get(k);
        return o instanceof Boolean b ? b : defaut;
    }

    public static String texte(Map<?, ?> m, String k, String defaut) {
        Object o = m.get(k);
        return o instanceof String s ? s : defaut;
    }
}
