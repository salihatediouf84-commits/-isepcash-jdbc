package sn.isep.place_marche.ui;

import sn.isep.isepcash.ConnexionBD;
import sn.isep.place_marche.modele.Utilisateur;
import sn.isep.place_marche.modele.EtatOffre;
import sn.isep.place_marche.modele.StatutBoutique;
import sn.isep.place_marche.modele.CritereRecherche;
import sn.isep.place_marche.modele.ResultatRecherche;
import sn.isep.place_marche.modele.TriCatalogue;
import sn.isep.place_marche.service.AvisService;
import sn.isep.place_marche.service.AdresseService;
import sn.isep.place_marche.service.BoutiqueService;
import sn.isep.place_marche.service.CatalogueService;
import sn.isep.place_marche.service.CompteService;
import sn.isep.place_marche.service.CommandeService;
import sn.isep.place_marche.service.CommissionService;
import sn.isep.place_marche.service.ExpeditionService;
import sn.isep.place_marche.service.ImpressionService;
import sn.isep.place_marche.service.PaiementService;
import sn.isep.place_marche.service.PanierService;
import sn.isep.place_marche.service.RechercheCatalogueService;
import sn.isep.place_marche.service.SimulateurPaiement;
import sn.isep.place_marche.service.SimulateurTransporteur;
import sn.isep.place_marche.service.StockService;
import sn.isep.place_marche.modele.ErreurMetierException;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.io.IOException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.math.BigDecimal;
import java.time.LocalDate;

public final class ApplicationSwing {
    private final JFrame fenetre = new JFrame("Place de marche multi-vendeurs");
    private final JTextField nom = new JTextField();
    private final JTextField email = new JTextField();
    private final JTextField telephone = new JTextField();
    private final JPasswordField motDePasse = new JPasswordField();
    private final JLabel etat = new JLabel("Connectez-vous ou creez un compte client.");
    private final CompteService comptes;
    private final CommandeService commandes;
    private final AdresseService adresses;
    private final BoutiqueService boutiques;
    private final CatalogueService catalogue;
    private final PanierService paniers;
    private final StockService stocks;
    private final PaiementService paiements;
    private final ExpeditionService expeditions;
    private final AvisService avis;
    private final CommissionService commissions;
    private final ImpressionService impressions;
    private final RechercheCatalogueService recherches;
    private final ScheduledExecutorService tachesArrierePlan =
            Executors.newSingleThreadScheduledExecutor(r -> {
                Thread thread = new Thread(r, "expiration-commandes");
                thread.setDaemon(true);
                return thread;
            });
    private volatile Utilisateur session;

    private ApplicationSwing(ConnexionBD connexion) {
        comptes = new CompteService(connexion);
        commandes = new CommandeService(connexion);
        adresses = new AdresseService(connexion);
        boutiques = new BoutiqueService(connexion);
        catalogue = new CatalogueService(connexion);
        paniers = new PanierService(connexion);
        stocks = new StockService(connexion);
        paiements = new PaiementService(connexion, new SimulateurPaiement());
        expeditions = new ExpeditionService(connexion, new SimulateurTransporteur());
        avis = new AvisService(connexion);
        commissions = new CommissionService(connexion);
        impressions = new ImpressionService(connexion);
        recherches = new RechercheCatalogueService(connexion);
        construireFenetre();
    }

    private void construireFenetre() {
        fenetre.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        fenetre.setSize(520, 330);
        fenetre.setLocationRelativeTo(null);
        fenetre.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                tachesArrierePlan.shutdownNow();
            }
        });
        tachesArrierePlan.scheduleWithFixedDelay(() -> {
            try {
                commandes.expirerCommandesEnAttente();
            } catch (RuntimeException ex) {
                Logger.getLogger(ApplicationSwing.class.getName()).log(
                        Level.SEVERE, "Expiration periodique des commandes impossible.", ex);
            }
        }, 1, 1, TimeUnit.MINUTES);

        JPanel formulaire = new JPanel(new GridLayout(0, 2, 8, 8));
        formulaire.setBorder(BorderFactory.createEmptyBorder(18, 18, 12, 18));
        formulaire.add(new JLabel("Nom (inscription)"));
        formulaire.add(nom);
        formulaire.add(new JLabel("E-mail"));
        formulaire.add(email);
        formulaire.add(new JLabel("Telephone (inscription)"));
        formulaire.add(telephone);
        formulaire.add(new JLabel("Mot de passe"));
        formulaire.add(motDePasse);

        JButton inscrire = new JButton("Creer un compte");
        JButton connecter = new JButton("Se connecter");
        JButton rechercher = new JButton("Parcourir le catalogue");
        inscrire.addActionListener(event -> inscrire());
        connecter.addActionListener(event -> connecter());
        rechercher.addActionListener(event -> {
            try {
                rechercherCatalogue();
            } catch (ErreurMetierException ex) {
                afficherErreur(ex.getMessage());
            }
        });

        JPanel actions = new JPanel();
        actions.add(inscrire);
        actions.add(connecter);
        actions.add(rechercher);
        fenetre.add(formulaire, BorderLayout.CENTER);
        fenetre.add(actions, BorderLayout.SOUTH);
        etat.setBorder(BorderFactory.createEmptyBorder(4, 18, 4, 18));
        fenetre.add(etat, BorderLayout.NORTH);
    }

    private void inscrire() {
        char[] secret = motDePasse.getPassword();
        String nomSaisi = nom.getText();
        String emailSaisi = email.getText();
        String telephoneSaisi = telephone.getText();
        lancer("Inscription en cours...", () -> {
            try {
                long id = comptes.inscrireClient(nomSaisi, emailSaisi, secret, telephoneSaisi);
                return "Compte client cree (numero " + id + "). Vous pouvez vous connecter.";
            } finally {
                java.util.Arrays.fill(secret, '\0');
            }
        });
    }

    private void connecter() {
        char[] secret = motDePasse.getPassword();
        String emailSaisi = email.getText();
        lancer("Connexion en cours...", () -> {
            try {
                Utilisateur utilisateur = comptes.connecter(emailSaisi, secret);
                session = utilisateur;
                return "Connecte : " + utilisateur.nom() + " (" + utilisateur.role() + ").";
            } finally {
                java.util.Arrays.fill(secret, '\0');
            }
        });
    }

    private void lancer(String message, ActionAsynchrone action) {
        etat.setText(message);
        new SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() {
                return action.executer();
            }

            @Override
            protected void done() {
                try {
                    String resultat = get();
                    etat.setText(resultat);
                    if (resultat.startsWith("Compte client cree")) {
                        JOptionPane.showMessageDialog(fenetre, resultat);
                    }
                    if (resultat.startsWith("Connecte :")) {
                        afficherEspaceRole();
                    }
                    if (resultat.length() > 120 || resultat.startsWith("Resultats :")
                            || resultat.startsWith("Colis :") || resultat.startsWith("Suivi :")
                            || resultat.startsWith("Sous-commandes :")) {
                        JOptionPane.showMessageDialog(fenetre, resultat, "Resultat", JOptionPane.INFORMATION_MESSAGE);
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    afficherErreur("Traitement interrompu.");
                } catch (ExecutionException ex) {
                    Throwable cause = ex.getCause();
                    afficherErreur(cause instanceof ErreurMetierException
                            ? cause.getMessage() : "Erreur technique : " + cause.getMessage());
                } finally {
                    motDePasse.setText("");
                }
            }
        }.execute();
    }

    private void afficherErreur(String message) {
        etat.setText(message);
        JOptionPane.showMessageDialog(fenetre, message, "Erreur", JOptionPane.ERROR_MESSAGE);
    }

    private void afficherEspaceRole() {
        JPanel espace = new JPanel(new GridLayout(0, 2, 10, 10));
        espace.setBorder(BorderFactory.createEmptyBorder(18, 18, 18, 18));
        JLabel bienvenue = new JLabel("Bonjour " + session.nom() + " - " + session.role());
        fenetre.setTitle("Place de marche - " + session.role());
        JPanel tableauDeBord = new JPanel(new BorderLayout());
        tableauDeBord.add(bienvenue, BorderLayout.NORTH);
        tableauDeBord.add(etat, BorderLayout.SOUTH);
        switch (session.role()) {
            case CLIENT -> construireEspaceClient(espace);
            case VENDEUR -> construireEspaceVendeur(espace);
            case ADMIN -> construireEspaceAdmin(espace);
        }
        tableauDeBord.add(new JScrollPane(espace), BorderLayout.CENTER);
        fenetre.setContentPane(tableauDeBord);
        fenetre.setSize(760, 560);
        fenetre.revalidate();
        fenetre.repaint();
    }

    private void construireEspaceClient(JPanel espace) {
        ajouterBouton(espace, "Ajouter une adresse", this::ajouterAdresse);
        ajouterBouton(espace, "Ajouter une offre au panier", this::ajouterAuPanier);
        ajouterBouton(espace, "Consulter le panier",
                () -> lancer("Lecture du panier...", () -> paniers.consulter(session).toString()));
        ajouterBouton(espace, "Passer une commande", this::passerCommande);
        ajouterBouton(espace, "Payer une commande", this::payerCommande);
        ajouterBouton(espace, "Annuler une commande", this::annulerCommande);
        ajouterBouton(espace, "Consulter mes colis", () -> lancer("Lecture des colis...",
                () -> "Colis : " + expeditions.colisClient(session)));
        ajouterBouton(espace, "Historique d'un colis", this::suivreColis);
        ajouterBouton(espace, "Historique des commandes",
                () -> lancer("Lecture de l'historique...",
                        () -> commandes.historiqueClient(session).toString()));
        ajouterBouton(espace, "Laisser un avis", this::laisserAvis);
        ajouterBouton(espace, "Imprimer une facture", this::imprimerFacture);
        ajouterBouton(espace, "Demander une boutique", this::demanderBoutique);
    }

    private void construireEspaceVendeur(JPanel espace) {
        ajouterBouton(espace, "Publier une offre", this::publierOffre);
        ajouterBouton(espace, "Ajuster un stock", this::ajusterStock);
        ajouterBouton(espace, "Preparer une sous-commande", this::preparerSousCommande);
        ajouterBouton(espace, "Creer une expedition", this::creerExpedition);
        ajouterBouton(espace, "Mettre a jour le suivi", this::mettreAJourSuivi);
        ajouterBouton(espace, "Mes sous-commandes",
                () -> lancer("Lecture des sous-commandes...",
                        () -> "Sous-commandes : " + commandes.commandesDuVendeur(session)));
        ajouterBouton(espace, "Imprimer un bon", this::imprimerBonPreparation);
        ajouterBouton(espace, "Imprimer une etiquette", this::imprimerEtiquette);
        ajouterBouton(espace, "Imprimer un releve", this::imprimerReleve);
    }

    private void construireEspaceAdmin(JPanel espace) {
        ajouterBouton(espace, "Moderer une boutique", this::modererBoutique);
        ajouterBouton(espace, "Creer une categorie", this::creerCategorie);
        ajouterBouton(espace, "Creer un produit", this::creerProduit);
        ajouterBouton(espace, "Configurer une commission", this::configurerCommission);
    }

    private void ajouterBouton(JPanel parent, String libelle, Runnable preparation) {
        JButton bouton = new JButton(libelle);
        bouton.addActionListener(event -> {
            try {
                preparation.run();
            } catch (ErreurMetierException ex) {
                afficherErreur(ex.getMessage());
            }
        });
        parent.add(bouton);
    }

    private void ajouterAdresse() {
        String libelle = demanderTexte("Libelle de l'adresse");
        String ligne1 = demanderTexte("Adresse");
        String ville = demanderTexte("Ville");
        if (libelle == null || ligne1 == null || ville == null) return;
        String code = JOptionPane.showInputDialog(fenetre, "Code postal (facultatif)");
        boolean parDefaut = JOptionPane.showConfirmDialog(fenetre,
                "Definir comme adresse par defaut ?", "Adresse", JOptionPane.YES_NO_OPTION)
                == JOptionPane.YES_OPTION;
        lancer("Enregistrement de l'adresse...", () -> {
            long id = adresses.ajouter(session, libelle, ligne1, ville, code, parDefaut);
            return "Adresse enregistree (numero " + id + ").";
        });
    }

    private void ajouterAuPanier() {
        Long offreId = demanderLong("Numero de l'offre");
        Integer quantite = demanderEntier("Quantite");
        if (offreId == null || quantite == null) return;
        lancer("Mise a jour du panier...", () -> {
            paniers.ajouter(session, offreId, quantite);
            return "Offre ajoutee au panier.";
        });
    }

    private void passerCommande() {
        Long adresseId = demanderLong("Numero de l'adresse de livraison");
        if (adresseId == null) return;
        lancer("Validation du panier...", () -> {
            long id = commandes.validerPanier(session, adresseId);
            return "Commande creee (numero " + id + "). Le stock est reserve pendant 15 minutes.";
        });
    }

    private void payerCommande() {
        Long commandeId = demanderLong("Numero de la commande");
        if (commandeId == null) return;
        lancer("Paiement en mode simulation...", () -> {
            var resultat = paiements.payer(session, commandeId);
            return "Paiement " + resultat.statut() + " — transaction " + resultat.transactionId();
        });
    }

    private void annulerCommande() {
        Long commandeId = demanderLong("Numero de la commande");
        if (commandeId == null || JOptionPane.showConfirmDialog(fenetre,
                "Confirmer l'annulation de cette commande ?", "Confirmation",
                JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
        lancer("Annulation / remboursement en cours...", () -> {
            paiements.annuler(session, commandeId);
            return "Commande annulee; le remboursement a ete traite si elle etait payee.";
        });
    }

    private void suivreColis() {
        Long expeditionId = demanderLong("Numero de l'expedition");
        if (expeditionId == null) return;
        lancer("Lecture du suivi...", () -> "Suivi : "
                + expeditions.historiqueClient(session, expeditionId));
    }

    private void laisserAvis() {
        Long ligneId = demanderLong("Numero de ligne de commande livree");
        Integer note = demanderEntier("Note de 1 a 5");
        if (ligneId == null || note == null) return;
        String commentaire = JOptionPane.showInputDialog(fenetre, "Commentaire (facultatif)");
        lancer("Enregistrement de l'avis...", () -> {
            avis.laisser(session, ligneId, note, commentaire);
            return "Avis enregistre.";
        });
    }

    private void imprimerFacture() {
        Long commandeId = demanderLong("Numero de la commande");
        if (commandeId == null) return;
        lancer("Preparation de l'apercu...", () -> {
            impressions.previsualiserFacture(fenetre, session, commandeId);
            return "Apercu de facture en preparation.";
        });
    }

    private void demanderBoutique() {
        String nomBoutique = demanderTexte("Nom de boutique");
        String description = JOptionPane.showInputDialog(fenetre, "Description");
        String versement = demanderTexte("Coordonnees de reversement");
        if (nomBoutique == null || versement == null) return;
        lancer("Envoi de la demande...", () -> {
            long id = boutiques.demanderOuverture(session, nomBoutique, description, versement);
            return "Demande enregistree (boutique " + id + "). Reconnectez-vous apres validation.";
        });
    }

    private void publierOffre() {
        Long boutiqueId = demanderLong("Numero de votre boutique validee");
        Long produitId = demanderLong("Numero du produit");
        BigDecimal prix = demanderMontant("Prix");
        Integer stock = demanderEntier("Stock initial");
        Integer seuil = demanderEntier("Seuil d'alerte");
        if (boutiqueId == null || produitId == null || prix == null || stock == null || seuil == null) {
            return;
        }
        Object etatOffre = JOptionPane.showInputDialog(fenetre, "Etat de l'offre",
                "Publication", JOptionPane.QUESTION_MESSAGE, null,
                EtatOffre.values(), EtatOffre.NEUF);
        if (etatOffre == null) return;
        lancer("Publication de l'offre...", () -> {
            long id = catalogue.publierOffre(session, produitId, boutiqueId, prix, stock, seuil,
                    (EtatOffre) etatOffre);
            return "Offre publiee (numero " + id + ").";
        });
    }

    private void ajusterStock() {
        Long offreId = demanderLong("Numero de l'offre");
        Integer quantite = demanderEntier("Nouveau stock physique");
        if (offreId == null || quantite == null) return;
        lancer("Mise a jour du stock...", () -> {
            stocks.ajuster(session, offreId, quantite);
            return "Stock mis a jour.";
        });
    }

    private void preparerSousCommande() {
        Long id = demanderLong("Numero de la sous-commande");
        if (id == null) return;
        lancer("Preparation de la sous-commande...", () -> {
            expeditions.preparer(session, id);
            return "Sous-commande en preparation.";
        });
    }

    private void creerExpedition() {
        Long id = demanderLong("Numero de la sous-commande");
        if (id == null) return;
        String transporteur = JOptionPane.showInputDialog(fenetre, "Transporteur", "Simulateur");
        if (transporteur == null || transporteur.isBlank()) return;
        lancer("Creation de l'expedition...", () -> expeditions.expedier(session, id, transporteur).toString());
    }

    private void mettreAJourSuivi() {
        Long id = demanderLong("Numero de l'expedition");
        if (id == null) return;
        lancer("Simulation de mise a jour du transporteur...",
                () -> expeditions.simulerProchaineMiseAJour(session, id).toString());
    }

    private void imprimerBonPreparation() {
        Long id = demanderLong("Numero de la sous-commande");
        if (id == null) return;
        lancer("Preparation de l'apercu...", () -> {
            impressions.previsualiserBonPreparation(fenetre, session, id);
            return "Apercu du bon en preparation.";
        });
    }

    private void imprimerEtiquette() {
        Long id = demanderLong("Numero de l'expedition");
        if (id == null) return;
        lancer("Preparation de l'apercu...", () -> {
            impressions.previsualiserEtiquette(fenetre, session, id);
            return "Apercu de l'etiquette en preparation.";
        });
    }

    private void imprimerReleve() {
        LocalDate debut = demanderDate("Date de debut (AAAA-MM-JJ)");
        LocalDate fin = demanderDate("Date de fin (AAAA-MM-JJ)");
        if (debut == null || fin == null) return;
        lancer("Preparation du releve...", () -> {
            impressions.previsualiserReleve(fenetre, session, debut, fin);
            return "Apercu du releve en preparation.";
        });
    }

    private void modererBoutique() {
        Long boutiqueId = demanderLong("Numero de la boutique");
        if (boutiqueId == null) return;
        Object statut = JOptionPane.showInputDialog(fenetre, "Nouveau statut",
                "Moderation", JOptionPane.QUESTION_MESSAGE, null,
                new StatutBoutique[]{StatutBoutique.VALIDEE, StatutBoutique.SUSPENDUE},
                StatutBoutique.VALIDEE);
        if (statut == null) return;
        if (statut == StatutBoutique.SUSPENDUE
                && JOptionPane.showConfirmDialog(fenetre, "Suspendre la boutique ?",
                "Confirmation", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return;
        }
        lancer("Mise a jour de la boutique...", () -> {
            boutiques.moderer(session, boutiqueId, (StatutBoutique) statut);
            return "Statut de la boutique mis a jour.";
        });
    }

    private void creerCategorie() {
        String nomCategorie = demanderTexte("Nom de la categorie");
        String parent = JOptionPane.showInputDialog(fenetre,
                "Numero de la categorie parente (laisser vide pour une racine)");
        if (nomCategorie == null) return;
        Long parentId = parent == null || parent.isBlank() ? null : convertirLong(parent);
        lancer("Creation de la categorie...", () -> {
            long id = catalogue.creerCategorie(session, nomCategorie, parentId);
            return "Categorie creee (numero " + id + ").";
        });
    }

    private void creerProduit() {
        Long categorieId = demanderLong("Numero de la categorie");
        String nomProduit = demanderTexte("Nom du produit");
        if (categorieId == null || nomProduit == null) return;
        String description = JOptionPane.showInputDialog(fenetre, "Description");
        String marque = JOptionPane.showInputDialog(fenetre, "Marque (facultatif)");
        lancer("Creation du produit...", () -> {
            long id = catalogue.creerProduit(session, categorieId, nomProduit, description, marque);
            return "Produit cree (numero " + id + ").";
        });
    }

    private void configurerCommission() {
        Object portee = JOptionPane.showInputDialog(fenetre, "Portee du taux",
                "Commission", JOptionPane.QUESTION_MESSAGE, null,
                new String[]{"Plateforme", "Boutique", "Categorie"}, "Plateforme");
        if (portee == null) return;
        Long cible = "Plateforme".equals(portee) ? null : demanderLong("Numero de la boutique/categorie");
        if (!"Plateforme".equals(portee) && cible == null) return;
        BigDecimal taux = demanderMontant("Taux (ex. 0.10 pour 10 %)");
        if (taux == null) return;
        lancer("Mise a jour de la commission...", () -> {
            if ("Plateforme".equals(portee)) commissions.definirTauxDefaut(session, taux);
            else if ("Boutique".equals(portee)) commissions.definirTauxBoutique(session, cible, taux);
            else commissions.definirTauxCategorie(session, cible, taux);
            return "Taux de commission mis a jour.";
        });
    }

    private void rechercherCatalogue() {
        String texte = JOptionPane.showInputDialog(fenetre, "Nom ou description");
        if (texte == null) return;
        Long categorie = demanderLongOptionnel("Categorie (identifiant, facultatif)");
        Long vendeur = demanderLongOptionnel("Boutique (identifiant, facultatif)");
        BigDecimal prixMin = demanderMontantOptionnel("Prix minimum (facultatif)");
        BigDecimal prixMax = demanderMontantOptionnel("Prix maximum (facultatif)");
        String marque = JOptionPane.showInputDialog(fenetre, "Marque (facultatif)");
        Object tri = JOptionPane.showInputDialog(fenetre, "Tri", "Recherche",
                JOptionPane.QUESTION_MESSAGE, null, TriCatalogue.values(), TriCatalogue.PERTINENCE);
        if (tri == null) return;
        int choixDisponibilite = JOptionPane.showConfirmDialog(fenetre,
                "Limiter aux offres disponibles ?", "Recherche", JOptionPane.YES_NO_CANCEL_OPTION);
        if (choixDisponibilite == JOptionPane.CANCEL_OPTION
                || choixDisponibilite == JOptionPane.CLOSED_OPTION) return;
        CritereRecherche criteres;
        try {
            criteres = new CritereRecherche(texte, categorie, prixMin, prixMax,
                    vendeur, marque, java.util.Map.of(), choixDisponibilite == JOptionPane.YES_OPTION,
                    null, (TriCatalogue) tri, 0, 20);
        } catch (IllegalArgumentException ex) {
            throw new ErreurMetierException(ex.getMessage(), ex);
        }
        lancer("Recherche du catalogue...", () -> formaterRecherche(recherches.rechercher(criteres)));
    }

    private String formaterRecherche(ResultatRecherche resultat) {
        StringBuilder texte = new StringBuilder("Resultats : ").append(resultat.total()).append('\n');
        resultat.offres().forEach(offre -> texte.append(offre.offreId()).append(" | ")
                .append(offre.nomProduit()).append(" | ").append(offre.boutique())
                .append(" | ").append(offre.prix()).append(" FCFA | Stock ")
                .append(offre.stockDisponible()).append('\n'));
        texte.append("\nFacettes :\n");
        resultat.facettes().forEach((nom, valeurs) ->
                texte.append(nom).append(" : ").append(valeurs).append('\n'));
        return texte.toString();
    }

    private String demanderTexte(String invite) {
        String valeur = JOptionPane.showInputDialog(fenetre, invite);
        return valeur == null || valeur.isBlank() ? null : valeur.trim();
    }

    private Long demanderLong(String invite) {
        String valeur = JOptionPane.showInputDialog(fenetre, invite);
        return valeur == null ? null : convertirLong(valeur);
    }

    private Integer demanderEntier(String invite) {
        String valeur = JOptionPane.showInputDialog(fenetre, invite);
        if (valeur == null) return null;
        try {
            return Integer.valueOf(valeur.trim());
        } catch (NumberFormatException ex) {
            throw new ErreurMetierException("Saisissez un nombre entier valide.");
        }
    }

    private BigDecimal demanderMontant(String invite) {
        String valeur = JOptionPane.showInputDialog(fenetre, invite);
        if (valeur == null) return null;
        try {
            return new BigDecimal(valeur.trim().replace(',', '.'));
        } catch (NumberFormatException ex) {
            throw new ErreurMetierException("Saisissez un montant valide.");
        }
    }

    private Long demanderLongOptionnel(String invite) {
        String valeur = JOptionPane.showInputDialog(fenetre, invite);
        return valeur == null || valeur.isBlank() ? null : convertirLong(valeur);
    }

    private BigDecimal demanderMontantOptionnel(String invite) {
        String valeur = JOptionPane.showInputDialog(fenetre, invite);
        if (valeur == null || valeur.isBlank()) return null;
        try {
            return new BigDecimal(valeur.trim().replace(',', '.'));
        } catch (NumberFormatException ex) {
            throw new ErreurMetierException("Saisissez un montant valide.");
        }
    }

    private LocalDate demanderDate(String invite) {
        String valeur = JOptionPane.showInputDialog(fenetre, invite);
        if (valeur == null) return null;
        try {
            return LocalDate.parse(valeur.trim());
        } catch (java.time.format.DateTimeParseException ex) {
            throw new ErreurMetierException("Date invalide; utilisez AAAA-MM-JJ.");
        }
    }

    private Long convertirLong(String valeur) {
        try {
            return Long.valueOf(valeur.trim());
        } catch (NumberFormatException ex) {
            throw new ErreurMetierException("Saisissez un identifiant valide.");
        }
    }

    @FunctionalInterface
    private interface ActionAsynchrone {
        String executer();
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                ConnexionBD connexion = ConnexionBD.depuisFichier("db.properties");
                new ApplicationSwing(connexion).fenetre.setVisible(true);
            } catch (IOException ex) {
                JOptionPane.showMessageDialog(null,
                        "Configuration de base de donnees introuvable : " + ex.getMessage(),
                        "Erreur de configuration", JOptionPane.ERROR_MESSAGE);
            }
        });
    }
}
