# Terraform : créer la VM Azure de CreditSim

Ce dossier crée, avec une seule commande, tout ce qu'il faut sur Azure : un groupe de ressources, un réseau, une adresse IP publique fixe, un pare-feu (SSH depuis votre adresse, HTTP pour tous) et une VM Ubuntu 22.04. Au premier démarrage, la VM installe Docker, récupère les deux dépôts, crée le fichier `.env` avec des secrets aléatoires et lance la pile (`docker-compose.azure.yml`).

## Prérequis
- Terraform 1.5 ou plus récent
- Azure CLI (`az`), connecté avec `az login`
- Une clé SSH (`ssh-keygen -t rsa -b 4096` si vous n'en avez pas)

## Étapes
1. `az login`
2. Copier `terraform.tfvars.example` en `terraform.tfvars` et remplacer `ssh_adresse_autorisee` par votre adresse IP publique suivie de `/32`.
3. Lancer :

```
terraform init
terraform plan
terraform apply
```

4. À la fin, Terraform affiche `url_application` et `commande_ssh`. L'application répond après quelques minutes (construction des images).
5. Se connecter à la VM et récupérer le mot de passe Grafana : `grep GRAFANA ~/creditsim/.env`
6. Si l'IA est activée, télécharger les modèles : voir la page « Déploiement sur Azure » de la documentation.

## Économiser le crédit Azure
- Arrêter la VM sans la supprimer : dans le portail, bouton **Arrêter** (désallouer).
- Tout supprimer : `terraform destroy`

## Fichiers
| Fichier | Rôle |
| --- | --- |
| `main.tf` | Ressources Azure |
| `variables.tf` | Paramètres (région, taille de VM, IA, monitoring) |
| `outputs.tf` | Adresse IP, URL et commande SSH |
| `cloud-init.yaml` | Installation de Docker et démarrage de la pile au premier boot |
