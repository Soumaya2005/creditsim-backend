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

## Scoring piloté par l'IA (Ollama)

Le scoring est fait par un modèle local servi par [Ollama](https://ollama.com) (`OllamaAnalyseService`).
Le modèle reçoit le dossier (âge, situation, revenus, charges, montant, durée) et les paramètres de la banque
(taux de base, seuil d'endettement). Il **calcule lui-même** : le taux proposé, la mensualité
`M = C·t / (1 − (1 + t)^−n)`, le taux d'endettement, le score sur 100 et la décision (accord, refus, étude).
La justification en français est ajoutée au motif.

Garde-fous (`ScoringHybride`) :
- la mensualité annoncée par l'IA est **recalculée par le code** ; si l'écart dépasse 2 %, la valeur exacte est
  retenue et le motif l'indique (un modèle de langage se trompe parfois en arithmétique) ;
- le taux d'endettement affiché est toujours recalculé avec la mensualité retenue ;
- un **âge hors des limites** reste un refus, même si l'IA accorde ;
- le taux proposé est borné entre le taux de base et le taux de base + 5 points ;
- la décision est **préliminaire** : le gestionnaire la valide ou la rejette (motif obligatoire pour un rejet).

Si Ollama est éteint, trop lent ou répond mal, ou si l'administrateur met `ia_activee` à 0, le **moteur de règles**
(`MoteurRegleScoring`, calculs et seuils fixes) décide seul et le motif le précise.

Installer Ollama : https://ollama.com, puis `ollama pull llama3` (autre modèle : variable `OLLAMA_MODEL`).
Avec Docker, le backend joint Ollama sur ta machine via `OLLAMA_URL=http://host.docker.internal:11434` (valeur par défaut).

Le seuil d'endettement, le taux de base, les âges limites et `ia_activee` (table `parametres_scoring`) se modifient par
`PUT /api/admin/parametres/{nom}`.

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
