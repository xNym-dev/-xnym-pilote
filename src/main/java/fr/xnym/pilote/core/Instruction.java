package fr.xnym.pilote.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Une instruction d'itinéraire. Les boucles et les « Si » contiennent d'autres instructions. */
public final class Instruction {

    public enum Type {
        AVANCER("Avancer", "Blocs", 1, false),
        RECULER("Reculer", "Blocs", 1, false),
        GAUCHE("Gauche", "Blocs", 1, false),
        DROITE("Droite", "Blocs", 1, false),
        MONTER("Monter", "Blocs", 1, false),
        DESCENDRE("Descendre", "Blocs", 1, false),
        SAUTER("Sauter", null, 0, false),
        TOURNER("Tourner", "Degrés (+ = droite)", 90, false),
        ATTENDRE("Attendre", "Secondes", 1, false),
        BOUCLE("Boucle", "Fois (0 = ∞)", 2, true),
        SI("Si (condition)", null, 0, true),
        POINT("Point de contrôle", null, 0, false),
        APPELER("Appeler un itinéraire", null, 0, false);

        public final String nom;
        public final String unite;
        public final double defaut;
        public final boolean conteneur;

        Type(String nom, String unite, double defaut, boolean conteneur) {
            this.nom = nom;
            this.unite = unite;
            this.defaut = defaut;
            this.conteneur = conteneur;
        }

        public static Type depuis(String s) {
            for (Type t : values()) if (t.name().equalsIgnoreCase(s)) return t;
            return AVANCER;
        }
    }

    public enum Condition {
        BLOC_DEVANT("bloc devant"),
        RIEN_DEVANT("rien devant"),
        AU_SOL("au sol"),
        EN_AIR("en l'air"),
        DANS_EAU("dans l'eau"),
        Y_SUP("Y ≥"),
        Y_INF("Y ≤");

        public final String nom;

        Condition(String nom) { this.nom = nom; }

        public boolean avecValeur() { return this == Y_SUP || this == Y_INF; }

        public static Condition depuis(String s) {
            for (Condition c : values()) if (c.name().equalsIgnoreCase(s)) return c;
            return BLOC_DEVANT;
        }
    }

    public Type type;
    public double valeur;
    /** Attendre : durée aléatoire ajoutée (0 à valeur2 secondes). */
    public double valeur2;
    /** Nom du point de contrôle ou de l'itinéraire appelé. */
    public String texte = "";
    public Condition condition = Condition.BLOC_DEVANT;
    public final List<Instruction> enfants = new ArrayList<>();

    public Instruction(Type type, double valeur) {
        this.type = type;
        this.valeur = valeur;
    }

    public Instruction copie() {
        Instruction c = new Instruction(type, valeur);
        c.valeur2 = valeur2;
        c.texte = texte;
        c.condition = condition;
        for (Instruction e : enfants) c.enfants.add(e.copie());
        return c;
    }

    public String decrire() {
        switch (type) {
            case AVANCER: case RECULER: case GAUCHE: case DROITE: case MONTER: case DESCENDRE:
                return type.nom + " " + fmt(valeur) + (Math.abs(valeur) > 1 ? " blocs" : " bloc");
            case SAUTER:
                return "Sauter";
            case TOURNER:
                return "Tourner " + fmt(Math.abs(valeur)) + "° " + (valeur >= 0 ? "à droite" : "à gauche");
            case ATTENDRE:
                return "Attendre " + fmt(valeur) + " s" + (valeur2 > 0 ? " (+0 à " + fmt(valeur2) + " s)" : "");
            case BOUCLE:
                return Math.round(valeur) <= 0 ? "Boucle ∞" : "Boucle ×" + Math.round(valeur);
            case SI:
                return "Si " + condition.nom + (condition.avecValeur() ? " " + fmt(valeur) : "");
            case POINT:
                return "◆ " + (texte.isBlank() ? "Point de contrôle" : texte);
            case APPELER:
                return "Appeler « " + texte + " »";
            default:
                return type.nom;
        }
    }

    public static String fmt(double d) {
        if (d == Math.rint(d)) return String.valueOf((long) d);
        return String.valueOf(Math.round(d * 100) / 100.0);
    }

    public Map<String, Object> versJson() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("type", type.name());
        m.put("valeur", valeur);
        if (valeur2 != 0) m.put("valeur2", valeur2);
        if (!texte.isEmpty()) m.put("texte", texte);
        if (type == Type.SI) m.put("condition", condition.name());
        if (!enfants.isEmpty()) {
            List<Object> l = new ArrayList<>();
            for (Instruction e : enfants) l.add(e.versJson());
            m.put("enfants", l);
        }
        return m;
    }

    public static Instruction depuisJson(Map<?, ?> m) {
        Instruction i = new Instruction(Type.depuis(Json.texte(m, "type", "AVANCER")), Json.nombre(m, "valeur", 1));
        i.valeur2 = Json.nombre(m, "valeur2", 0);
        i.texte = Json.texte(m, "texte", "");
        i.condition = Condition.depuis(Json.texte(m, "condition", "BLOC_DEVANT"));
        if (m.get("enfants") instanceof List<?> l) {
            for (Object o : l) if (o instanceof Map<?, ?> e) i.enfants.add(depuisJson(e));
        }
        return i;
    }
}
