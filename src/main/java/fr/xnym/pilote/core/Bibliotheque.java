package fr.xnym.pilote.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Tous les itinéraires enregistrés, sauvegardés dans un fichier JSON. */
public final class Bibliotheque {
    public final List<Itineraire> itineraires = new ArrayList<>();

    public Itineraire trouver(String nom) {
        if (nom == null) return null;
        for (Itineraire i : itineraires) if (i.nom.equalsIgnoreCase(nom.trim())) return i;
        return null;
    }

    public String versJson() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("format", 1);
        List<Object> l = new ArrayList<>();
        for (Itineraire i : itineraires) l.add(i.versJson());
        m.put("itineraires", l);
        return Json.ecrire(m);
    }

    public static Bibliotheque depuisJson(String s) {
        Bibliotheque b = new Bibliotheque();
        Object o = Json.lire(s);
        if (o instanceof Map<?, ?> m && m.get("itineraires") instanceof List<?> l) {
            for (Object e : l) if (e instanceof Map<?, ?> im) b.itineraires.add(Itineraire.depuisJson(im));
        }
        return b;
    }

    /** Charge le fichier ; s'il est absent, crée l'exemple. Un fichier illisible est mis de côté (.casse). */
    public static Bibliotheque charger(Path fichier) {
        try {
            if (Files.exists(fichier)) {
                return depuisJson(Files.readString(fichier, StandardCharsets.UTF_8));
            }
        } catch (IOException | RuntimeException e) {
            try {
                Files.move(fichier, fichier.resolveSibling(fichier.getFileName() + ".casse"), StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException ignore) {
                // rien de plus à faire
            }
        }
        Bibliotheque b = new Bibliotheque();
        b.itineraires.add(exemple());
        return b;
    }

    /** Écriture atomique : fichier temporaire puis remplacement. */
    public void sauvegarder(Path fichier) throws IOException {
        Files.createDirectories(fichier.getParent());
        Path tmp = fichier.resolveSibling(fichier.getFileName() + ".tmp");
        Files.writeString(tmp, versJson(), StandardCharsets.UTF_8);
        try {
            Files.move(tmp, fichier, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            Files.move(tmp, fichier, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** L'exemple du cahier des charges. */
    public static Itineraire exemple() {
        Itineraire it = new Itineraire("Exemple");
        it.repetitions = 5;
        it.instructions.add(new Instruction(Instruction.Type.AVANCER, 15));
        it.instructions.add(new Instruction(Instruction.Type.DROITE, 4));
        it.instructions.add(new Instruction(Instruction.Type.AVANCER, 8));
        it.instructions.add(new Instruction(Instruction.Type.MONTER, 3));
        it.instructions.add(new Instruction(Instruction.Type.GAUCHE, 6));
        it.instructions.add(new Instruction(Instruction.Type.RECULER, 2));
        return it;
    }
}
