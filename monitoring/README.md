# Monitoring de CreditSim

La pile de monitoring mesure ce que consomme chaque conteneur (CPU, mémoire, réseau) et affiche le résultat dans Grafana.

| Composant | Rôle | Accès |
| --- | --- | --- |
| cAdvisor | Lit les métriques de chaque conteneur Docker | interne |
| Prometheus | Collecte et stocke les métriques 15 jours | interne |
| Grafana | Tableau de bord « CreditSim - Conteneurs » (déjà installé) | `127.0.0.1:3000` sur la VM |

## Démarrer
Dans `.env`, ajouter `GRAFANA_PASSWORD=...`, puis, depuis `~/creditsim` :

```
docker compose --env-file .env -f creditsim-backend/docker-compose.azure.yml --profile monitoring up -d
```

## Ouvrir Grafana
Grafana n'est pas exposé sur Internet. Ouvrir un tunnel SSH depuis votre PC :

```
ssh -L 3000:127.0.0.1:3000 azureuser@<adresse-ip>
```

Puis ouvrir http://localhost:3000 dans le navigateur. Identifiant `admin`, mot de passe = `GRAFANA_PASSWORD`. Le tableau de bord est dans le dossier **CreditSim**.

## Ce que montre le tableau de bord
- CPU par service (db, backend, frontend, ollama)
- Mémoire par service
- Réseau reçu par service
- Nombre de conteneurs actifs

Si un panneau « Conteneurs actifs » tombe à 0 ou baisse, un service s'est arrêté : `docker compose ... ps` indique lequel.
