# Place de marche multi-vendeurs

Application de bureau Java 17 avec Swing, JDBC, MySQL 8 et Maven.

## Contenu

- `docs/use-cases.puml`, `docs/classes.puml` : diagrammes sources PlantUML.
- `docs/modele_relationnel.md` : modèle relationnel et traçabilité EF/RG.
- `docs/rapport_j5.pdf` : rapport J5 (21 pages).
- `docs/rapport_j5.html` : source modifiable du rapport.
- `schema.sql` : création du schéma de développement.

## Prérequis

- JDK 17 ou plus récent
- Maven 3.9+
- MySQL 8

## Base de données et configuration

`schema.sql` crée la base `place_marche` et supprime/recrée les tables métier.
L’exécuter uniquement sur une base de développement jetable, jamais sur une base
contenant des données à conserver :

```powershell
mysql -u root -p < schema.sql
Copy-Item src\main\resources\db.properties.example src\main\resources\db.properties
```

Modifier ensuite `src/main/resources/db.properties` avec un compte MySQL local
dédié. Ce fichier est ignoré par Git afin de ne pas publier les identifiants.

## Compiler, tester et lancer

```powershell
mvn clean test package
mvn exec:java
```

## Jeu de démonstration

Depuis la racine du projet, le programme demande un mot de passe de démonstration
(8 caractères minimum) et crée des comptes, boutiques, catégories, produits, offres,
adresses et paniers. Si la console ne permet pas la saisie masquée, définir
`PLACE_MARCHE_DEMO_PASSWORD` avant le lancement.

```powershell
mvn exec:java '-Dexec.mainClass=sn.isep.place_marche.outil.PeuplementDemo'
```

Le nombre de clients peut être défini en ajoutant
`'-Dexec.args=--clients 50'` à la commande.

## Injecteur de charge

L’injecteur exerce les réservations concurrentes sur une offre existante, mesure
débit et latence moyenne, puis libère ses propres réservations. Les mouvements
restent historisés.

```powershell
mvn exec:java '-Dexec.mainClass=sn.isep.place_marche.outil.InjecteurCharge' '-Dexec.args=--offer-id 1 --threads 8 --operations 100 --quantity 1'
```

Le peuplement et l’injecteur sont des outils de démonstration. Ils ne satisfont pas
encore le volume et le scénario complet de performance imposés par l’énoncé J4;
aucune mesure comparative réelle n’est annoncée dans le rapport.

## État des validations

`mvn clean test package` passe avec 12 tests unitaires. Les parcours JDBC doivent
être validés sur une instance MySQL 8 locale avant une démonstration complète.
