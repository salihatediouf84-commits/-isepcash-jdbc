package sn.isep.place_marche.modele;

public record Adresse(long id, String libelle, String ligne1, String ville,
                      String codePostal, boolean parDefaut) {
}
