package com.agrotrack.infrastructure.adapters.in.web;

import com.agrotrack.application.dto.LotDto;
import com.agrotrack.domain.model.entities.Lot;
import com.agrotrack.domain.model.entities.User;
import com.agrotrack.domain.model.enums.LotType;
import com.agrotrack.domain.model.enums.UserRole;
import com.agrotrack.domain.port.in.lot.CreateLotUseCase;
import com.agrotrack.domain.port.in.lot.GetLotsByFarmUseCase;
import com.agrotrack.infrastructure.security.CustomUserDetails;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class LotControllerTest {

    private MockMvc mockMvc;

    @Mock
    private CreateLotUseCase createLotUseCase;

    @Mock
    private GetLotsByFarmUseCase getLotsByFarmUseCase;

    @Mock
    private com.agrotrack.application.mapper.ApplicationDtoMapper applicationDtoMapper;

    @InjectMocks
    private LotController lotController;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(lotController)
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void authenticateAs(UUID farmId, UserRole role) {
        User mockUser = mock(User.class);
        when(mockUser.getRoleForFarm(farmId)).thenReturn(Optional.of(role));
        CustomUserDetails principal = new CustomUserDetails(mockUser);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities())
        );
    }

    @Test
    void testGetLotsByFarm_ShouldReturn200() throws Exception {
        UUID farmId = UUID.randomUUID();
        when(getLotsByFarmUseCase.executeGetLotsByFarm(farmId))
                .thenReturn(List.of(LotDto.builder().idLot(UUID.randomUUID()).name("Lot 1").build()));

        mockMvc.perform(get("/api/v1/lots/farm/" + farmId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Lot 1"));
    }

    @Test
    void testCreateLot_ShouldReturn201() throws Exception {
        UUID farmId = UUID.randomUUID();
        authenticateAs(farmId, UserRole.OWNER);

        LotDto lotDto = LotDto.builder()
                .name("New Lot")
                .hectares(10.5)
                .type(LotType.AGRICULTURAL)
                .build();

        Lot mockLot = mock(Lot.class);
        UUID mockId = UUID.randomUUID();
        when(mockLot.getIdLot()).thenReturn(mockId);

        when(createLotUseCase.executeCreateLot(
                any(), any(), anyDouble(), any(), any(), any(), any()
        )).thenReturn(mockLot);

        when(applicationDtoMapper.toLotDto(mockLot))
                .thenReturn(LotDto.builder().idLot(mockId).name("New Lot").build());

        mockMvc.perform(post("/api/v1/lots/farm/" + farmId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(lotDto)))
                .andExpect(status().isCreated());
    }

    @Test
    void testCreateLot_AgronomistCannotCreatePasture_ShouldReturn403() throws Exception {
        UUID farmId = UUID.randomUUID();
        authenticateAs(farmId, UserRole.AGRONOMIST);

        LotDto lotDto = LotDto.builder()
                .name("Potrero Ganadero")
                .hectares(12.0)
                .type(LotType.PASTURE)
                .build();

        mockMvc.perform(post("/api/v1/lots/farm/" + farmId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(lotDto)))
                .andExpect(status().isForbidden());
    }
}
