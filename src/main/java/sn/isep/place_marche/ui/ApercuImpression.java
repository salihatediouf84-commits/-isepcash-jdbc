package sn.isep.place_marche.ui;

import sn.isep.place_marche.modele.DocumentCommercial;
import sn.isep.place_marche.modele.LigneDocument;

import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingWorker;
import java.awt.BorderLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.print.PageFormat;
import java.awt.print.PrinterException;
import java.awt.print.PrinterJob;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;

public final class ApercuImpression {
    private ApercuImpression() {
    }

    public static void afficher(java.awt.Frame parent, DocumentCommercial document) {
        String contenu = formater(document);
        JDialog apercu = new JDialog(parent, "Apercu avant impression — " + document.titre(), true);
        JTextArea texte = new JTextArea(contenu);
        texte.setEditable(false);
        texte.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        apercu.add(new JScrollPane(texte), BorderLayout.CENTER);

        JButton imprimer = new JButton("Imprimer / Enregistrer en PDF");
        imprimer.addActionListener(event -> imprimer(apercu, document, contenu));
        JPanel actions = new JPanel();
        actions.add(imprimer);
        apercu.add(actions, BorderLayout.SOUTH);
        apercu.setSize(760, 560);
        apercu.setLocationRelativeTo(parent);
        apercu.setVisible(true);
    }

    private static void imprimer(JDialog parent, DocumentCommercial document, String contenu) {
        PrinterJob job = PrinterJob.getPrinterJob();
        job.setJobName(document.titre() + " " + document.numero());
        job.setPrintable(new DocumentPrintable(contenu));
        if (!job.printDialog()) return;
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws PrinterException {
                job.print();
                return null;
            }

            @Override
            protected void done() {
                try {
                    get();
                    JOptionPane.showMessageDialog(parent, "Document envoye a l'imprimante.");
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    JOptionPane.showMessageDialog(parent, "Impression interrompue.");
                } catch (ExecutionException ex) {
                    JOptionPane.showMessageDialog(parent,
                            "Echec de l'impression : " + ex.getCause().getMessage(),
                            "Erreur d'impression", JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }

    private static String formater(DocumentCommercial document) {
        StringBuilder texte = new StringBuilder();
        texte.append("PLACE DE MARCHE MULTI-VENDEURS\n")
                .append(document.titre()).append('\n')
                .append("Numero : ").append(document.numero()).append('\n')
                .append("Date : ").append(document.date()).append('\n')
                .append(document.destinataire()).append("\n\n")
                .append("Article                         Qt  Prix unitaire  Total\n")
                .append("---------------------------------------------------------\n");
        for (LigneDocument ligne : document.lignes()) {
            texte.append(String.format("%-30.30s %3d %13s %10s%n", ligne.description(),
                    ligne.quantite(), montant(ligne.prixUnitaire()), montant(ligne.total())));
        }
        texte.append("---------------------------------------------------------\n")
                .append("Total brut : ").append(montant(document.total())).append('\n');
        if (!"Facture client".equals(document.titre())) {
            texte.append("Commissions : ").append(montant(document.totalCommissions())).append('\n')
                    .append("Net vendeur : ").append(montant(document.totalNet())).append('\n');
        }
        return texte.toString();
    }

    private static String montant(java.math.BigDecimal montant) {
        return String.format("%,.2f FCFA", montant);
    }

    private static final class DocumentPrintable implements java.awt.print.Printable {
        private final List<String> lignes;

        private DocumentPrintable(String texte) {
            this.lignes = new ArrayList<>(List.of(texte.split("\\R", -1)));
        }

        @Override
        public int print(Graphics graphics, PageFormat format, int pageIndex) throws PrinterException {
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                g.translate(format.getImageableX(), format.getImageableY());
                g.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 10));
                int pas = g.getFontMetrics().getHeight() + 2;
                int lignesParPage = (int) (format.getImageableHeight() / pas);
                int debut = pageIndex * lignesParPage;
                if (debut >= lignes.size()) return NO_SUCH_PAGE;
                for (int i = 0; i < lignesParPage && debut + i < lignes.size(); i++) {
                    g.drawString(lignes.get(debut + i), 0, (i + 1) * pas);
                }
                return PAGE_EXISTS;
            } finally {
                g.dispose();
            }
        }
    }
}
