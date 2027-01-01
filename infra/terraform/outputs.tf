output "adresse_ip" {
  description = "Adresse IP publique de la VM"
  value       = azurerm_public_ip.ip.ip_address
}

output "url_application" {
  description = "Adresse de l'application (disponible quelques minutes après la création)"
  value       = "http://${azurerm_public_ip.ip.ip_address}"
}

output "commande_ssh" {
  description = "Commande pour se connecter à la VM"
  value       = "ssh ${var.utilisateur}@${azurerm_public_ip.ip.ip_address}"
}
