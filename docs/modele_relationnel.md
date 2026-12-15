# Modele relationnel MySQL

## Tables principales

| Table | Cle primaire | Clefs et associations |
|---|---|---|
| utilisateur | id | role, email unique |
| adresse | id | utilisateur_id |
| boutique | id | utilisateur_id unique, statut |
| categorie | id | categorie_parente_id auto-reference |
| taux_commission | id | boutique_id ou categorie_id |
| produit | id | categorie_id |
| attribut_produit | id | nom unique |
| produit_attribut | produit_id, attribut_id, valeur | association plusieurs-a-plusieurs |
| offre | id | produit_id, boutique_id, version |
| mouvement_stock | id | offre_id |
| panier | id | utilisateur_id unique |
| ligne_panier | id | panier_id, offre_id |
| commande | id | utilisateur_id, adresse_id |
| sous_commande | id | commande_id, boutique_id |
| ligne_commande | id | sous_commande_id, offre_id |
| paiement | id | commande_id, transaction_id unique |
| expedition | id | sous_commande_id unique |
| evenement_suivi | id | expedition_id |
| avis | id | utilisateur_id, ligne_commande_id unique |

## Contraintes et choix

- Les statuts sont stockes comme des `ENUM` ou des valeurs controlees.
- Les montants sont `DECIMAL(12,2)` et manipules en Java avec `BigDecimal`.
- Les dates sont `DATETIME(6)` ou `TIMESTAMP`; les types Java sont `LocalDateTime`.
- `produit_attribut` represente une association plusieurs-a-plusieurs avec une valeur.
- `categorie.categorie_parente_id` est une auto-association avec suppression refusee.
- `offre` porte la contrainte unique `(produit_id, boutique_id, etat)` pour RG-02.
- `stock_reserve <= stock_physique` est protege par les transactions et RG-03.
- `offre.version` sert au verrouillage optimiste pour RG-07.
- Une ligne de commande conserve `prix_unitaire`, `taux_commission`, `commission` et `montant_vendeur`.
- `paiement.transaction_id` est unique pour rendre la confirmation idempotente.

## Couverture EF/RG

| Classes / tables | Exigences | Regles |
|---|---|---|
| Utilisateur, Adresse | EF-01, EF-04 | RG-15 |
| Boutique, TauxCommission | EF-02, EF-03 | RG-01, RG-08 |
| Categorie, Produit, Offre | EF-05, EF-06, EF-07, EF-08 | RG-01, RG-02 |
| Panier, LignePanier | EF-16 | RG-04, RG-05 |
| Commande, SousCommande, LigneCommande | EF-17, EF-18, EF-19 | RG-05, RG-06, RG-11, RG-12 |
| MouvementStock, Offre | EF-13, EF-14, EF-15 | RG-03, RG-07 |
| Paiement | EF-20, EF-21, EF-24 | RG-10 |
| LigneCommande | EF-22, EF-23 | RG-08, RG-09 |
| Expedition, EvenementSuivi | EF-25, EF-26, EF-27 | RG-13 |
| Avis | EF-28 | RG-14 |
