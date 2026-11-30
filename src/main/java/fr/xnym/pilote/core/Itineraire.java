package fr.xnym.pilote.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Un itinéraire nommé : une liste d'instructions et ses réglages. */
public final class Itineraire {
    public String nom;
    public final List<Instruction> instructions = new ArrayList<>();
    /** Nombre de passages complets ; 0 = à l'infini. */
    public int repetitions = 1;
    public boolean sprint = false;
    /** Se recentre sur les blocs et garde des directions à 90° pour des distances exactes. */
    public boolean aligner = true;
    /** S'arrête au lieu d'avancer au-dessus d'un trou de 2 blocs ou plus. */
    public boolean eviterVide = true;
    /** Saute automatiquement les obstacles d'un bloc pendant un déplacement. */
    public boolean sauterObstacles = true;
    /** Pause entre deux instructions, en secondes. */
    public double delai = 0;

    public Itineraire(String nom) {
        this.nom = nom;
    }

    public Itineraire copie() {
        Itineraire c = new Itineraire(nom);
        for (Instruction i : instructions) c.instructions.add(i.copie());
        c.repetitions = repetitions;
        c.sprint = sprint;
        c.aligner = aligner;
        c.eviterVide = eviterVide;
        c.sauterObstacles = sauterObstacles;
        c.delai = delai;
        return c;
    }

    public Map<String, Object> versJson() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("nom", nom);
        m.put("repetitions", repetitions);
        m.put("sprint", sprint);
        m.put("aligner", aligner);
        m.put("eviterVide", eviterVide);
        m.put("sauterObstacles", sauterObstacles);
        m.put("delai", delai);
        List<Object> l = new ArrayList<>();
        for (Instruction i : instructions) l.add(i.versJson());
        m.put("instructions", l);
        return m;
    }

    public static Itineraire depuisJson(Map<?, ?> m) {
        Itineraire it = new Itineraire(Json.texte(m, "nom", "Itinéraire"));
        it.repetitions = (int) Math.max(0, Math.round(Json.nombre(m, "repetitions", 1)));
        it.sprint = Json.booleen(m, "sprint", false);
        it.aligner = Json.booleen(m, "aligner", true);
        it.eviterVide = Json.booleen(m, "eviterVide", true);
        it.sauterObstacles = Json.booleen(m, "sauterObstacles", true);
        it.delai = Math.max(0, Json.nombre(m, "delai", 0));
        if (m.get("instructions") instanceof List<?> l) {
            for (Object o : l) if (o instanceof Map<?, ?> e) it.instructions.add(Instruction.depuisJson(e));
        }
        return it;
    }
}
