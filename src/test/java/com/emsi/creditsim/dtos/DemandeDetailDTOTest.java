package com.emsi.creditsim.dtos;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DemandeDetailDTOTest {

    @Test
    void codeCouleurSelonLeScore() {
        assertThat(DemandeDetailDTO.couleur(95)).isEqualTo("VERT");
        assertThat(DemandeDetailDTO.couleur(70)).isEqualTo("VERT");
        assertThat(DemandeDetailDTO.couleur(69)).isEqualTo("ORANGE");
        assertThat(DemandeDetailDTO.couleur(40)).isEqualTo("ORANGE");
        assertThat(DemandeDetailDTO.couleur(39)).isEqualTo("ROUGE");
        assertThat(DemandeDetailDTO.couleur(null)).isEqualTo("ORANGE");
    }
}
