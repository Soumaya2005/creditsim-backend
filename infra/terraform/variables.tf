variable "nom" {
  description = "Préfixe des ressources Azure"
  type        = string
  default     = "creditsim"
}

variable "region" {
  description = "Région Azure (choisir une région autorisée par votre abonnement Azure for Students)"
  type        = string
  default     = "francecentral"
}

variable "taille_vm" {
  description = "Taille de la VM : Standard_B2ms (8 Go) avec l'IA, Standard_B2s (4 Go) sans l'IA"
  type        = string
  default     = "Standard_B2ms"
}

variable "utilisateur" {
  description = "Nom de l'utilisateur administrateur de la VM"
  type        = string
  default     = "azureuser"
}

variable "cle_ssh_publique" {
  description = "Chemin de la clé SSH publique (fichier .pub)"
  type        = string
  default     = "~/.ssh/id_rsa.pub"
}

variable "ssh_adresse_autorisee" {
  description = "Adresse IP (ou plage CIDR) autorisée à se connecter en SSH, par exemple 41.250.10.20/32"
  type        = string
}

variable "depot_backend" {
  description = "Adresse Git du dépôt backend"
  type        = string
  default     = "https://github.com/Soumaya2005/creditsim-backend"
}

variable "depot_frontend" {
  description = "Adresse Git du dépôt frontend"
  type        = string
  default     = "https://github.com/Soumaya2005/creditsim-frontend"
}

variable "activer_ia" {
  description = "Démarrer Ollama (IA locale)"
  type        = bool
  default     = true
}

variable "activer_monitoring" {
  description = "Démarrer Prometheus, cAdvisor et Grafana"
  type        = bool
  default     = true
}
