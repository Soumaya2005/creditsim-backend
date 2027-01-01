# Infrastructure Azure de CreditSim : une VM Ubuntu avec Docker, une IP publique fixe et un pare-feu (NSG).
# Utilisation : voir README.md dans ce dossier.

terraform {
  required_version = ">= 1.5"
  required_providers {
    azurerm = {
      source  = "hashicorp/azurerm"
      version = "~> 3.100"
    }
  }
}

provider "azurerm" {
  features {}
}

locals {
  # Profils Docker Compose à démarrer : "ia" (Ollama) et "monitoring" (Prometheus + Grafana)
  profils = join(" ", concat(
    var.activer_ia ? ["--profile ia"] : [],
    var.activer_monitoring ? ["--profile monitoring"] : []
  ))
}

resource "azurerm_resource_group" "rg" {
  name     = "${var.nom}-rg"
  location = var.region
}

resource "azurerm_virtual_network" "vnet" {
  name                = "${var.nom}-vnet"
  address_space       = ["10.10.0.0/16"]
  location            = azurerm_resource_group.rg.location
  resource_group_name = azurerm_resource_group.rg.name
}

resource "azurerm_subnet" "subnet" {
  name                 = "${var.nom}-subnet"
  resource_group_name  = azurerm_resource_group.rg.name
  virtual_network_name = azurerm_virtual_network.vnet.name
  address_prefixes     = ["10.10.1.0/24"]
}

resource "azurerm_public_ip" "ip" {
  name                = "${var.nom}-ip"
  location            = azurerm_resource_group.rg.location
  resource_group_name = azurerm_resource_group.rg.name
  allocation_method   = "Static"
  sku                 = "Standard"
}

# Pare-feu : SSH depuis votre adresse seulement, HTTP pour tout le monde. Rien d'autre n'est ouvert.
resource "azurerm_network_security_group" "nsg" {
  name                = "${var.nom}-nsg"
  location            = azurerm_resource_group.rg.location
  resource_group_name = azurerm_resource_group.rg.name

  security_rule {
    name                       = "ssh"
    priority                   = 100
    direction                  = "Inbound"
    access                     = "Allow"
    protocol                   = "Tcp"
    source_port_range          = "*"
    destination_port_range     = "22"
    source_address_prefix      = var.ssh_adresse_autorisee
    destination_address_prefix = "*"
  }

  security_rule {
    name                       = "http"
    priority                   = 110
    direction                  = "Inbound"
    access                     = "Allow"
    protocol                   = "Tcp"
    source_port_range          = "*"
    destination_port_range     = "80"
    source_address_prefix      = "*"
    destination_address_prefix = "*"
  }
}

resource "azurerm_network_interface" "nic" {
  name                = "${var.nom}-nic"
  location            = azurerm_resource_group.rg.location
  resource_group_name = azurerm_resource_group.rg.name

  ip_configuration {
    name                          = "interne"
    subnet_id                     = azurerm_subnet.subnet.id
    private_ip_address_allocation = "Dynamic"
    public_ip_address_id          = azurerm_public_ip.ip.id
  }
}

resource "azurerm_network_interface_security_group_association" "nsg_nic" {
  network_interface_id      = azurerm_network_interface.nic.id
  network_security_group_id = azurerm_network_security_group.nsg.id
}

resource "azurerm_linux_virtual_machine" "vm" {
  name                  = "${var.nom}-vm"
  location              = azurerm_resource_group.rg.location
  resource_group_name   = azurerm_resource_group.rg.name
  size                  = var.taille_vm
  admin_username        = var.utilisateur
  network_interface_ids = [azurerm_network_interface.nic.id]

  disable_password_authentication = true

  admin_ssh_key {
    username   = var.utilisateur
    public_key = file(var.cle_ssh_publique)
  }

  os_disk {
    caching              = "ReadWrite"
    storage_account_type = "Standard_LRS"
    disk_size_gb         = 64
  }

  source_image_reference {
    publisher = "Canonical"
    offer     = "0001-com-ubuntu-server-jammy"
    sku       = "22_04-lts-gen2"
    version   = "latest"
  }

  # Au premier démarrage : installe Docker, récupère les deux dépôts, crée .env et lance la pile
  custom_data = base64encode(templatefile("${path.module}/cloud-init.yaml", {
    utilisateur = var.utilisateur
    depot_back  = var.depot_backend
    depot_front = var.depot_frontend
    profils     = local.profils
  }))
}
