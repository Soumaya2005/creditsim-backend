package com.emsi.creditsim.services.impl;

import com.emsi.creditsim.entities.Client;
import com.emsi.creditsim.entities.DemandeCredit;
import com.emsi.creditsim.services.DocumentService;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;

/** Génère la fiche PDF d'un dossier avec OpenPDF. */
@Service
public class DocumentServiceImpl implements DocumentService {

    @Override
    public byte[] genererFicheDemande(DemandeCredit d) {
        Client c = d.getClient();
        ByteArrayOutputStream sortie = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4, 40, 40, 50, 50);
        try {
            PdfWriter.getInstance(document, sortie);
            document.open();

            Font titre = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18);
            Font sousTitre = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 13);
            document.add(new Paragraph("CreditSim - Dossier de crédit n°" + d.getId(), titre));
            document.add(new Paragraph(" "));

            document.add(new Paragraph("Client", sousTitre));
            document.add(tableau(
                    "Nom et prénom", c.getNom() + " " + c.getPrenom(),
                    "E-mail", c.getEmail(),
                    "CIN", c.getCin(),
                    "Téléphone", c.getTelephone(),
                    "Adresse", c.getAdresse() == null ? "-" : c.getAdresse(),
                    "Âge", c.getAge() + " ans"));
            document.add(new Paragraph(" "));

            document.add(new Paragraph("Demande", sousTitre));
            document.add(tableau(
                    "Montant", d.getMontant() + " DH",
                    "Durée", d.getDureeMois() + " mois",
                    "Revenus mensuels", d.getRevenusMensuels() + " DH",
                    "Charges mensuelles", d.getChargesMensuelles() + " DH",
                    "Situation professionnelle", d.getSituationPro(),
                    "Date de dépôt", String.valueOf(d.getDateSoumission())));
            document.add(new Paragraph(" "));

            document.add(new Paragraph("Analyse et décision", sousTitre));
            document.add(tableau(
                    "Score de risque", d.getScoreRisque() == null ? "-" : d.getScoreRisque() + "/100",
                    "Taux proposé", d.getTauxPropose() == null ? "-" : d.getTauxPropose() + " %",
                    "Statut", String.valueOf(d.getStatut()),
                    "Motif", d.getMotifDecision() == null ? "-" : d.getMotifDecision(),
                    "Commentaire interne", d.getCommentaireInterne() == null ? "-" : d.getCommentaireInterne(),
                    "Gestionnaire", d.getGestionnaire() == null ? "-"
                            : d.getGestionnaire().getPrenom() + " " + d.getGestionnaire().getNom()));
        } catch (DocumentException e) {
            throw new IllegalStateException("Impossible de générer le PDF", e);
        } finally {
            if (document.isOpen()) {
                document.close();
            }
        }
        return sortie.toByteArray();
    }

    @Override
    public byte[] genererRecapitulatifClient(DemandeCredit d) {
        Client c = d.getClient();
        ByteArrayOutputStream sortie = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4, 40, 40, 50, 50);
        try {
            PdfWriter.getInstance(document, sortie);
            document.open();

            Font titre = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18);
            Font sousTitre = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 13);
            document.add(new Paragraph("CreditSim - Récapitulatif de votre demande n°" + d.getId(), titre));
            document.add(new Paragraph(" "));

            document.add(new Paragraph("Demandeur", sousTitre));
            document.add(tableau(
                    "Nom et prénom", c.getNom() + " " + c.getPrenom(),
                    "E-mail", c.getEmail(),
                    "Téléphone", c.getTelephone()));
            document.add(new Paragraph(" "));

            document.add(new Paragraph("Votre demande", sousTitre));
            document.add(tableau(
                    "Montant", d.getMontant() + " DH",
                    "Durée", d.getDureeMois() + " mois",
                    "Revenus mensuels", d.getRevenusMensuels() + " DH",
                    "Charges mensuelles", d.getChargesMensuelles() + " DH",
                    "Situation professionnelle", d.getSituationPro(),
                    "Date de dépôt", String.valueOf(d.getDateSoumission())));
            document.add(new Paragraph(" "));

            document.add(new Paragraph("Résultat", sousTitre));
            String mensualite = d.getTauxPropose() == null ? "-"
                    : CalculCredit.mensualite(d.getMontant(), d.getDureeMois(), d.getTauxPropose()) + " DH";
            document.add(tableau(
                    "Statut", String.valueOf(d.getStatut()),
                    "Score de risque", d.getScoreRisque() == null ? "-" : d.getScoreRisque() + "/100",
                    "Taux annuel proposé", d.getTauxPropose() == null ? "-" : d.getTauxPropose() + " %",
                    "Mensualité", mensualite,
                    "Motif", d.getMotifDecision() == null ? "-" : d.getMotifDecision()));
        } catch (DocumentException e) {
            throw new IllegalStateException("Impossible de générer le PDF", e);
        } finally {
            if (document.isOpen()) {
                document.close();
            }
        }
        return sortie.toByteArray();
    }

    /** Tableau à deux colonnes (libellé, valeur) construit à partir d'une liste de paires. */
    private PdfPTable tableau(String... paires) {
        PdfPTable table = new PdfPTable(2);
        table.setWidthPercentage(100);
        table.setSpacingBefore(6);
        Font gras = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10);
        Font normal = FontFactory.getFont(FontFactory.HELVETICA, 10);
        for (int i = 0; i < paires.length; i += 2) {
            table.addCell(new Paragraph(paires[i], gras));
            table.addCell(new Paragraph(paires[i + 1], normal));
        }
        return table;
    }
}
