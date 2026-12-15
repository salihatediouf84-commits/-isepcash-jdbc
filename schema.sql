CREATE DATABASE IF NOT EXISTS place_marche
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;
USE place_marche;

SET FOREIGN_KEY_CHECKS = 0;
DROP TABLE IF EXISTS avis;
DROP TABLE IF EXISTS evenement_suivi;
DROP TABLE IF EXISTS expedition;
DROP TABLE IF EXISTS paiement;
DROP TABLE IF EXISTS ligne_commande;
DROP TABLE IF EXISTS sous_commande;
DROP TABLE IF EXISTS commande;
DROP TABLE IF EXISTS ligne_panier;
DROP TABLE IF EXISTS panier;
DROP TABLE IF EXISTS mouvement_stock;
DROP TABLE IF EXISTS produit_attribut;
DROP TABLE IF EXISTS attribut_produit;
DROP TABLE IF EXISTS offre;
DROP TABLE IF EXISTS produit;
DROP TABLE IF EXISTS categorie;
DROP TABLE IF EXISTS taux_commission;
DROP TABLE IF EXISTS boutique;
DROP TABLE IF EXISTS adresse;
DROP TABLE IF EXISTS utilisateur;
SET FOREIGN_KEY_CHECKS = 1;

CREATE TABLE utilisateur (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  nom VARCHAR(120) NOT NULL,
  email VARCHAR(180) NOT NULL,
  mot_de_passe_hash VARCHAR(255) NOT NULL,
  telephone VARCHAR(30) NOT NULL,
  role ENUM('CLIENT','VENDEUR','ADMIN') NOT NULL DEFAULT 'CLIENT',
  cree_le DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  UNIQUE KEY uk_utilisateur_email (email)
) ENGINE=InnoDB;

CREATE TABLE adresse (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  utilisateur_id BIGINT UNSIGNED NOT NULL,
  libelle VARCHAR(80) NOT NULL,
  ligne1 VARCHAR(180) NOT NULL,
  ligne2 VARCHAR(180) NULL,
  ville VARCHAR(100) NOT NULL,
  code_postal VARCHAR(20) NULL,
  par_defaut BOOLEAN NOT NULL DEFAULT FALSE,
  PRIMARY KEY (id),
  KEY idx_adresse_utilisateur (utilisateur_id),
  CONSTRAINT fk_adresse_utilisateur FOREIGN KEY (utilisateur_id)
    REFERENCES utilisateur(id)
) ENGINE=InnoDB;

CREATE TABLE boutique (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  utilisateur_id BIGINT UNSIGNED NOT NULL,
  nom VARCHAR(150) NOT NULL,
  description TEXT NULL,
  coordonnees_reversement VARCHAR(255) NOT NULL,
  statut ENUM('EN_ATTENTE','VALIDEE','SUSPENDUE') NOT NULL DEFAULT 'EN_ATTENTE',
  cree_le DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  UNIQUE KEY uk_boutique_utilisateur (utilisateur_id),
  KEY idx_boutique_statut (statut),
  CONSTRAINT fk_boutique_utilisateur FOREIGN KEY (utilisateur_id)
    REFERENCES utilisateur(id)
) ENGINE=InnoDB;

CREATE TABLE categorie (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  nom VARCHAR(120) NOT NULL,
  categorie_parente_id BIGINT UNSIGNED NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_categorie_nom_parent (nom, categorie_parente_id),
  KEY idx_categorie_parent (categorie_parente_id),
  CONSTRAINT fk_categorie_parent FOREIGN KEY (categorie_parente_id)
    REFERENCES categorie(id)
) ENGINE=InnoDB;

CREATE TABLE taux_commission (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  boutique_id BIGINT UNSIGNED NULL,
  categorie_id BIGINT UNSIGNED NULL,
  taux DECIMAL(5,4) NOT NULL,
  cle_defaut TINYINT GENERATED ALWAYS AS (
    CASE WHEN boutique_id IS NULL AND categorie_id IS NULL THEN 1 ELSE NULL END
  ) STORED,
  PRIMARY KEY (id),
  UNIQUE KEY uk_taux_boutique (boutique_id),
  UNIQUE KEY uk_taux_categorie (categorie_id),
  UNIQUE KEY uk_taux_defaut (cle_defaut),
  KEY idx_taux_default (id),
  CONSTRAINT fk_taux_boutique FOREIGN KEY (boutique_id)
    REFERENCES boutique(id),
  CONSTRAINT fk_taux_categorie FOREIGN KEY (categorie_id)
    REFERENCES categorie(id),
  CONSTRAINT ck_taux_commission CHECK (taux >= 0 AND taux <= 1),
  CONSTRAINT ck_taux_cible CHECK (boutique_id IS NULL OR categorie_id IS NULL)
) ENGINE=InnoDB;

INSERT INTO taux_commission (taux) VALUES (0.1000);

CREATE TABLE produit (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  categorie_id BIGINT UNSIGNED NOT NULL,
  nom VARCHAR(180) NOT NULL,
  description TEXT NULL,
  marque VARCHAR(120) NULL,
  cree_le DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  KEY idx_produit_categorie (categorie_id),
  KEY idx_produit_marque (marque),
  FULLTEXT KEY ft_produit_recherche (nom, description),
  CONSTRAINT fk_produit_categorie FOREIGN KEY (categorie_id)
    REFERENCES categorie(id)
) ENGINE=InnoDB;

CREATE TABLE attribut_produit (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  nom VARCHAR(80) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_attribut_nom (nom)
) ENGINE=InnoDB;

CREATE TABLE produit_attribut (
  produit_id BIGINT UNSIGNED NOT NULL,
  attribut_id BIGINT UNSIGNED NOT NULL,
  valeur VARCHAR(120) NOT NULL,
  PRIMARY KEY (produit_id, attribut_id),
  KEY idx_produit_attribut_valeur (attribut_id, valeur),
  CONSTRAINT fk_pa_produit FOREIGN KEY (produit_id) REFERENCES produit(id),
  CONSTRAINT fk_pa_attribut FOREIGN KEY (attribut_id) REFERENCES attribut_produit(id)
) ENGINE=InnoDB;

CREATE TABLE offre (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  produit_id BIGINT UNSIGNED NOT NULL,
  boutique_id BIGINT UNSIGNED NOT NULL,
  prix DECIMAL(12,2) NOT NULL,
  stock_physique INT UNSIGNED NOT NULL DEFAULT 0,
  stock_reserve INT UNSIGNED NOT NULL DEFAULT 0,
  seuil_alerte INT UNSIGNED NOT NULL DEFAULT 0,
  version INT UNSIGNED NOT NULL DEFAULT 0,
  etat ENUM('NEUF','OCCASION') NOT NULL,
  active BOOLEAN NOT NULL DEFAULT TRUE,
  cree_le DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  UNIQUE KEY uk_offre_vendeur_produit_etat (boutique_id, produit_id, etat),
  KEY idx_offre_recherche (active, prix, produit_id, boutique_id),
  CONSTRAINT fk_offre_produit FOREIGN KEY (produit_id) REFERENCES produit(id),
  CONSTRAINT fk_offre_boutique FOREIGN KEY (boutique_id) REFERENCES boutique(id),
  CONSTRAINT ck_offre_prix CHECK (prix >= 0),
  CONSTRAINT ck_offre_stock CHECK (stock_reserve <= stock_physique)
) ENGINE=InnoDB;

CREATE TABLE mouvement_stock (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  offre_id BIGINT UNSIGNED NOT NULL,
  type ENUM('ENTREE','SORTIE','RESERVATION','LIBERATION','AJUSTEMENT') NOT NULL,
  quantite INT NOT NULL,
  reference VARCHAR(100) NULL,
  cree_le DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  KEY idx_mouvement_offre_date (offre_id, cree_le),
  CONSTRAINT fk_mouvement_offre FOREIGN KEY (offre_id) REFERENCES offre(id)
) ENGINE=InnoDB;

CREATE TABLE panier (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  utilisateur_id BIGINT UNSIGNED NOT NULL,
  modifie_le DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
    ON UPDATE CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  UNIQUE KEY uk_panier_utilisateur (utilisateur_id),
  CONSTRAINT fk_panier_utilisateur FOREIGN KEY (utilisateur_id)
    REFERENCES utilisateur(id)
) ENGINE=InnoDB;

CREATE TABLE ligne_panier (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  panier_id BIGINT UNSIGNED NOT NULL,
  offre_id BIGINT UNSIGNED NOT NULL,
  quantite INT UNSIGNED NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_ligne_panier (panier_id, offre_id),
  KEY idx_ligne_panier_offre (offre_id),
  CONSTRAINT fk_lp_panier FOREIGN KEY (panier_id) REFERENCES panier(id),
  CONSTRAINT fk_lp_offre FOREIGN KEY (offre_id) REFERENCES offre(id),
  CONSTRAINT ck_ligne_panier_quantite CHECK (quantite > 0)
) ENGINE=InnoDB;

CREATE TABLE commande (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  utilisateur_id BIGINT UNSIGNED NOT NULL,
  adresse_id BIGINT UNSIGNED NOT NULL,
  numero VARCHAR(40) NOT NULL,
  statut ENUM('EN_ATTENTE_PAIEMENT','PAYEE','EXPIREE','ANNULEE','LIVREE',
    'REMBOURSEMENT_EN_COURS') NOT NULL,
  sous_total DECIMAL(12,2) NOT NULL DEFAULT 0,
  cree_le DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  expire_le DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_commande_numero (numero),
  KEY idx_commande_client_date (utilisateur_id, cree_le),
  KEY idx_commande_expiration (statut, expire_le),
  CONSTRAINT fk_commande_utilisateur FOREIGN KEY (utilisateur_id) REFERENCES utilisateur(id),
  CONSTRAINT fk_commande_adresse FOREIGN KEY (adresse_id) REFERENCES adresse(id)
) ENGINE=InnoDB;

CREATE TABLE sous_commande (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  commande_id BIGINT UNSIGNED NOT NULL,
  boutique_id BIGINT UNSIGNED NOT NULL,
  numero VARCHAR(40) NOT NULL,
  statut ENUM('EN_ATTENTE','PAYEE','EN_PREPARATION','EXPEDIEE','LIVREE','ANNULEE','EXPIREE') NOT NULL,
  sous_total DECIMAL(12,2) NOT NULL DEFAULT 0,
  PRIMARY KEY (id),
  UNIQUE KEY uk_sous_commande_numero (numero),
  KEY idx_sous_commande_boutique_statut (boutique_id, statut),
  CONSTRAINT fk_sc_commande FOREIGN KEY (commande_id) REFERENCES commande(id),
  CONSTRAINT fk_sc_boutique FOREIGN KEY (boutique_id) REFERENCES boutique(id)
) ENGINE=InnoDB;

CREATE TABLE ligne_commande (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  sous_commande_id BIGINT UNSIGNED NOT NULL,
  offre_id BIGINT UNSIGNED NOT NULL,
  quantite INT UNSIGNED NOT NULL,
  prix_unitaire DECIMAL(12,2) NOT NULL,
  sous_total DECIMAL(12,2) NOT NULL,
  taux_commission DECIMAL(5,4) NOT NULL,
  commission DECIMAL(12,2) NOT NULL,
  montant_vendeur DECIMAL(12,2) NOT NULL,
  PRIMARY KEY (id),
  KEY idx_ligne_commande_offre (offre_id),
  CONSTRAINT fk_lc_sous_commande FOREIGN KEY (sous_commande_id) REFERENCES sous_commande(id),
  CONSTRAINT fk_lc_offre FOREIGN KEY (offre_id) REFERENCES offre(id),
  CONSTRAINT ck_ligne_commande_quantite CHECK (quantite > 0)
) ENGINE=InnoDB;

CREATE TABLE paiement (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  commande_id BIGINT UNSIGNED NOT NULL,
  transaction_id VARCHAR(180) NOT NULL,
  montant DECIMAL(12,2) NOT NULL,
  statut ENUM('INITIE','ACCEPTE','REFUSE','REMBOURSE') NOT NULL,
  confirme_le DATETIME(6) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_paiement_transaction (transaction_id),
  KEY idx_paiement_commande (commande_id),
  CONSTRAINT fk_paiement_commande FOREIGN KEY (commande_id) REFERENCES commande(id)
) ENGINE=InnoDB;

CREATE TABLE expedition (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  sous_commande_id BIGINT UNSIGNED NOT NULL,
  transporteur VARCHAR(120) NOT NULL,
  numero_suivi VARCHAR(180) NOT NULL,
  expediee_le DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  UNIQUE KEY uk_expedition_sous_commande (sous_commande_id),
  UNIQUE KEY uk_expedition_suivi (numero_suivi),
  CONSTRAINT fk_expedition_sous_commande FOREIGN KEY (sous_commande_id)
    REFERENCES sous_commande(id)
) ENGINE=InnoDB;

CREATE TABLE evenement_suivi (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  expedition_id BIGINT UNSIGNED NOT NULL,
  statut ENUM('PREPAREE','EXPEDIEE','EN_TRANSIT','LIVREE','ECHEC') NOT NULL,
  horodatage DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  commentaire VARCHAR(255) NULL,
  PRIMARY KEY (id),
  KEY idx_suivi_expedition_date (expedition_id, horodatage),
  CONSTRAINT fk_suivi_expedition FOREIGN KEY (expedition_id) REFERENCES expedition(id)
) ENGINE=InnoDB;

CREATE TABLE avis (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  utilisateur_id BIGINT UNSIGNED NOT NULL,
  ligne_commande_id BIGINT UNSIGNED NOT NULL,
  note TINYINT UNSIGNED NOT NULL,
  commentaire TEXT NULL,
  cree_le DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  UNIQUE KEY uk_avis_ligne (utilisateur_id, ligne_commande_id),
  CONSTRAINT fk_avis_utilisateur FOREIGN KEY (utilisateur_id) REFERENCES utilisateur(id),
  CONSTRAINT fk_avis_ligne FOREIGN KEY (ligne_commande_id) REFERENCES ligne_commande(id),
  CONSTRAINT ck_avis_note CHECK (note BETWEEN 1 AND 5)
) ENGINE=InnoDB;
