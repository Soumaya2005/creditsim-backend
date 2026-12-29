# CreditSim — Backend (API REST)

API REST du simulateur de prêt **CreditSim** — Projet de Fin d'Année (PFA) EMSI, encadrant : M. Said Wahid.

**Spring Boot 4.1.3** · **Java 21** · **PostgreSQL 17** · **JWT** · **IA locale (Ollama)** · **Docker** · **Azure** · **DevSecOps**

Le frontend Angular est dans un autre dépôt : [`creditsim-frontend`](https://github.com/Soumaya2005/creditsim-frontend).

---

## 🚀 Lancer le projet

### Tout avec Docker (base + backend + frontend)

```bash
docker compose up --build
```
Application : http://localhost:4200

API : http://localhost:8080

Swagger : http://localhost:8080/swagger-ui.html
### Backend seul (depuis IntelliJ ou Maven)
```
docker compose up -d db          # PostgreSQL sur localhost:5432
./mvnw spring-boot:run           # (Windows : mvnw.cmd spring-boot:run)
```

### Avec l'IA (profil ia)
```
docker compose --profile ia up -d --build
```
### Télécharger les modèles dans le conteneur (une seule fois) :
```
docker compose exec ollama ollama pull qwen2.5:1.5b
```
## 🔐 Comptes de test

Créés automatiquement au démarrage par `DataInitializer` :

| Rôle | E-mail | Mot de passe |
| :--- | :--- | :--- |
| Administrateur | `admin@creditsim.com` | `Admin1234!` |
| Gestionnaire | `gestionnaire@creditsim.com` | `Gestion1234!` |

Les clients s'inscrivent eux-mêmes via `POST /api/auth/register`.

---

## 🏗️ Architecture

```text
com.emsi.creditsim
├── config/        SecurityConfig, JwtConfig, SwaggerConfig, DataInitializer, AsyncConfig
├── security/      JwtService
├── controllers/   AuthController, DemandeController, AdminController,
│                  SimulationController, AssistantController, NotificationController
├── services/      DemandeService, ScoringService, ParametreScoringService,
│                  NotificationService, NotificationClientService, DocumentService,
│                  AnalyseDemandeService, CustomUserDetailsService
│   └── impl/      ScoringHybride, MoteurRegleScoring, OllamaAnalyseService,
│                  NotificationServiceImpl, DocumentServiceImpl, CalculCredit
├── repositories/  Spring Data JPA
├── entities/      Utilisateur, Client, DemandeCredit, ParametreScoring, Notification
├── enums/         Role, StatutDemande, TypeNotification
├── dtos/          objets échangés avec le frontend
└── exceptions/    GlobalExceptionHandler, ResourceNotFoundException
```
Une requête traverse : filtre JWT → contrôleur (validation du DTO) → service (logique métier) → repository → PostgreSQL.
## 🗄️ Base de données


Cinq tables, créées par Hibernate à partir des entités :

- `utilisateurs` : comptes (client, gestionnaire, admin)
- `clients` : informations spécifiques au client (même clé primaire que l'utilisateur)
- `demandes_credit` : demandes de prêt (montant, durée, revenus, charges, score, statut…)
- `parametres_scoring` : seuils et taux configurables par l'admin
- `notifications` : notifications in-app
L'âge d'un client est calculé à partir de sa date de naissance.

Note : Les colonnes financières (montant, revenus_mensuels, charges_mensuelles, taux_propose) sont en NUMERIC(15, 2) pour éviter les débordements sur les gros montants.

## 🔒 Sécurité (JWT)

POST /api/auth/login renvoie un jeton JWT. Le frontend l'envoie dans l'en-tête Authorization: Bearer <jeton>.

| Chemin | Accès |
| :--- | :--- |
| `/api/public/**`, `/api/auth/login`, `/api/auth/register`, Swagger | public |
| `/api/client/**` | CLIENT |
| `/api/gestionnaire/**` | GESTIONNAIRE |
| `/api/admin/**` | ADMIN |
| `/api/assistant/**` | CLIENT |

Sans jeton valide : 401. Avec le mauvais rôle : 403.

##  🤖 Scoring piloté par l'IA (Ollama)

Le scoring est fait par un modèle local servi par Ollama (OllamaAnalyseService).

Le modèle reçoit le dossier (âge, situation, revenus, charges, montant, durée) et les paramètres de la banque
(taux de base, seuil d'endettement). Il calcule le taux proposé, la mensualité, le taux d'endettement,
le score sur 100 et la décision (accord, refus, étude). La justification en français est ajoutée au motif.

###  Garde-fous (ScoringHybride)
- La mensualité annoncée par l'IA est recalculée par le code ; si l'écart dépasse 2 %, la valeur exacte est retenue.
- Le taux d'endettement affiché est toujours recalculé avec la mensualité retenue.
- Un âge hors des limites reste un refus, même si l'IA accorde.
- Le taux proposé est borné entre le taux de base et le taux de base + 5 points.
- La décision est préliminaire : le statut reste `EN_ETUDE` et le gestionnaire valide ou rejette.

Si Ollama est éteint, trop lent ou répond mal, ou si l'administrateur met ia_activee à 0, le moteur de règles
(MoteurRegleScoring) décide seul et le motif le précise.

### Modèles utilisés

| Usage | Modèle | Taille |
| :--- | :--- | :--- |
| Scoring | `qwen2.5:1.5b` | 986 MB |
| Assistant | `qwen2.5:1.5b` | 986 MB |

## 📧 Notifications

- **In-app** : table `notifications`, affichées via une cloche dans l'interface.
- **E-mail** : sans serveur SMTP, les e-mails sont écrits dans les logs. Pour les envoyer vraiment, définir :
    - `SPRING_MAIL_HOST`
    - `SPRING_MAIL_PORT`
    - `SPRING_MAIL_USERNAME`
    - `SPRING_MAIL_PASSWORD`
    - `MAIL_FROM`
## 🧪 Tests
```
mvn verify        # tests JUnit (base H2) + rapport de couverture : target/site/jacoco/index.html
```
## 🔄 CI/CD (GitHub Actions)

Fichier .github/workflows/ci.yml :

- **build-test** : `mvn verify` (compilation, tests, couverture).
- **docker** : construit l'image, démarre PostgreSQL + backend, teste l'API avec `curl`.
- **trivy** : scanne l'image Docker avec Trivy (SARIF).
- **CD** : sur `main` ou un tag `v*`, publie `ghcr.io/<compte>/creditsim-backend` (tags `latest` et SHA court).
- 
## 🛡️ DevSecOps

- **Dependabot** : `.github/dependabot.yml` surveille les dépendances Maven.
- **CodeQL** : `.github/workflows/codeql.yml` analyse le code Java à chaque push.
- **Trivy** : scan des images Docker dans le job `trivy` du CI.
- **GitHub Secrets** : `DB_PASSWORD` et `JWT_SECRET` sont stockés dans Settings → Secrets → Actions.
- 
## ☁️ Déploiement Azure


L'application est déployée sur une VM Ubuntu (Azure for Students) :

- **Groupe de ressources** : `rg-creditsim-new`
- **VM** : `vm-creditsim` (Standard_B2ms, 2 vCPU, 8 Go)
- **IP publique** : `9.205.157.66`
- **Accès** : `http://9.205.157.66`
- **SSH** : port 22 restreint à l'IP de l'étudiant (`105.154.2.77/32`) dans le NSG `vm-creditsimNSG`
- **Conteneurs** : `db`, `backend`, `frontend`, `ollama` (profil `ia`)

Commandes utiles :

```bash
# Se connecter à la VM depuis Azure Cloud Shell
ssh -i ~/vmkey azureuser@9.205.157.66

# Voir l'état des conteneurs
cd ~/creditsim
docker compose -f docker-compose.azure.yml ps

# Arrêter la VM (économie de crédit)
az vm deallocate -g rg-creditsim-new -n vm-creditsim

# Redémarrer la VM
az vm start -g rg-creditsim-new -n vm-creditsim
```

## 📌 Notes pour le développement

- Le fichier `.env` (ignoré par Git) permet de surcharger les valeurs par défaut (DB, JWT, Ollama).
- `docker compose down` arrête les conteneurs (les données PostgreSQL sont conservées dans le volume `pgdata`).
- `docker compose down -v` supprime aussi les volumes (⚠️ efface la base).