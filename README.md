# CreditSim - Backend

API REST du simulateur de prêt **CreditSim** (PFA EMSI, encadrant : M. Said Wahid).
Spring Boot · Java · PostgreSQL · JWT · IA (Ollama) · Docker · GitHub Actions.

Le frontend Angular est dans un autre dépôt (`creditsim-frontend`).

## Lancer le projet

**Tout avec Docker** (base + backend + frontend) :

```bash
docker compose up --build
```

- Application : http://localhost:4200 (le frontend est téléchargé depuis GitHub Container Registry)
- API : http://localhost:8080 - documentation Swagger : http://localhost:8080/swagger-ui.html

**Backend seul, depuis IntelliJ ou Maven** :

```bash
docker compose up -d db          # PostgreSQL sur localhost:5432
./mvnw spring-boot:run           # (Windows : mvnw.cmd spring-boot:run)
```

Comptes créés au démarrage :

| Rôle | E-mail | Mot de passe |
|---|---|---|
| Administrateur | admin@creditsim.com | Admin1234! |
| Gestionnaire | gestionnaire@creditsim.com | Gestion1234! |

Les clients s'inscrivent eux-mêmes (`POST /api/auth/register`). Ces mots de passe sont uniquement pour le développement.

## Architecture

```
com.emsi.creditsim
├── config/        SecurityConfig, JwtConfig, SwaggerConfig, DataInitializer
├── security/      JwtService (génération du jeton)
├── controllers/   AuthController, DemandeController, AdminController, SimulationController
├── services/      DemandeService, ScoringService, ParametreScoringService, NotificationService, DocumentService
│   └── impl/      ScoringHybride, MoteurRegleScoring, OllamaAnalyseService, NotificationServiceImpl, DocumentServiceImpl, CalculCredit
├── repositories/  Spring Data JPA
├── entities/      Utilisateur, Client, DemandeCredit, ParametreScoring
├── enums/         Role, StatutDemande
├── dtos/          objets échangés avec le frontend
└── exceptions/    GlobalExceptionHandler, ResourceNotFoundException
```

Une requête traverse : filtre JWT, contrôleur (validation du DTO), service (logique métier), repository, PostgreSQL.

## Base de données

Quatre tables, créées par Hibernate à partir des entités : `utilisateurs`, `clients` (même clé primaire que
l'utilisateur), `demandes_credit`, `parametres_scoring`. L'âge d'un client est calculé à partir de sa date de naissance.

## Sécurité (JWT)

`POST /api/auth/login` renvoie un jeton. Le frontend l'envoie ensuite dans l'en-tête `Authorization: Bearer <jeton>`.
Sans jeton valide : **401**. Avec le mauvais rôle : **403**.

| Chemin | Accès |
|---|---|
| `/api/public/**`, `/api/auth/login`, `/api/auth/register`, Swagger | public |
| `/api/client/**` | CLIENT |
| `/api/gestionnaire/**` | GESTIONNAIRE |
| `/api/admin/**` | ADMIN |

## Scoring : moteur de règles + analyse IA (Ollama)

Le dossier est évalué en deux temps (`ScoringHybride`).

**1. Moteur de règles** (`MoteurRegleScoring`) : calculs exacts et garde-fous.
Mensualité `M = C·t / (1 − (1 + t)^−n)` avec `t = taux annuel / 12`, puis taux d'endettement = (charges + mensualité) / revenus.
- **Accord** : endettement <= seuil (40 % par défaut) et score >= 70.
- **Refus** : âge hors limites, endettement > seuil + 15 points, ou score < 40.
- **Étude manuelle** : tous les autres cas.

**2. Analyse IA** (`OllamaAnalyseService`) : un modèle local servi par [Ollama](https://ollama.com) reçoit le dossier et les
calculs déjà faits, et rend un score, une décision et une justification en français. On ne lui demande pas d'arithmétique,
seulement un jugement.
- Un **refus des règles** n'est jamais rediscuté par l'IA.
- L'IA **ne peut pas accorder seule** : l'accord exige que les règles ET l'IA soient d'accord, sinon le dossier part en étude manuelle.
- Score final = moyenne du score des règles et de celui de l'IA ; la justification de l'IA est ajoutée au motif.
- Si Ollama est éteint, trop lent ou répond mal, **les règles décident seules** et le motif le précise.
- L'administrateur peut désactiver l'IA avec le paramètre `ia_activee` (1 ou 0).

Installer Ollama : https://ollama.com, puis `ollama pull llama3` (autre modèle : variable `OLLAMA_MODEL`).
Avec Docker, le backend joint Ollama sur ta machine via `OLLAMA_URL=http://host.docker.internal:11434` (valeur par défaut).

Le seuil d'endettement, le taux de base, les âges limites et `ia_activee` (table `parametres_scoring`) se modifient par
`PUT /api/admin/parametres/{nom}`. Une décision automatique reste préliminaire : le gestionnaire la valide ou la rejette (avec motif).

## E-mails

Sans serveur SMTP, les e-mails sont seulement écrits dans les logs. Pour les envoyer vraiment, définir
`SPRING_MAIL_HOST`, `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD` (et `MAIL_FROM`).

## Tests

```bash
mvn verify        # tests JUnit (base H2) + rapport de couverture : target/site/jacoco/index.html
```

## CI/CD (GitHub Actions)

Fichier `.github/workflows/ci.yml` :

1. **build-test** : `mvn verify` (compilation, tests, couverture).
2. **docker** : construit l'image, démarre PostgreSQL + backend, teste l'API avec `curl` (401 sans jeton, connexion, route admin).
3. **CD** : sur `main` ou un tag `v*`, publie `ghcr.io/<compte>/creditsim-backend` (tags `latest` et SHA court).
