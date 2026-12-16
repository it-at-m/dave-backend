package de.muenchen.dave.services;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.sameInstance;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import de.muenchen.dave.domain.StadtbezirkEntity;
import de.muenchen.dave.domain.StadtbezirksviertelEntity;
import de.muenchen.dave.domain.dtos.GebietseinheitenDto;
import de.muenchen.dave.domain.dtos.StadtbezirkDto;
import de.muenchen.dave.domain.dtos.StadtbezirksviertelDto;
import de.muenchen.dave.domain.dtos.init.ConfigurationDto;
import de.muenchen.dave.domain.dtos.init.TenantConfigurationDto;
import de.muenchen.dave.domain.mapper.StadtbezirkMapper;
import de.muenchen.dave.domain.mapper.StadtbezirksviertelMapper;
import de.muenchen.dave.repositories.relationaldb.StadtbezirkRepository;
import de.muenchen.dave.repositories.relationaldb.StadtbezirksviertelRepository;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class StadtbezirkServiceTest {

    private StadtbezirkRepository stadtbezirkRepository;
    private StadtbezirksviertelRepository stadtbezirksviertelRepository;
    private StadtbezirkMapper stadtbezirkMapper;
    private StadtbezirksviertelMapper stadtbezirksviertelMapper;
    private StadtbezirkService stadtbezirkService;
    private TenantConfigurationDto tenantConfiguration;

    @BeforeEach
    void setUp() {
        stadtbezirkRepository = mock(StadtbezirkRepository.class);
        stadtbezirksviertelRepository = mock(StadtbezirksviertelRepository.class);
        stadtbezirkMapper = mock(StadtbezirkMapper.class);
        stadtbezirksviertelMapper = mock(StadtbezirksviertelMapper.class);
        ConfigurationService configurationService = mock(ConfigurationService.class);
        tenantConfiguration = new TenantConfigurationDto("", null, null);
        when(configurationService.getConfiguration()).thenReturn(new ConfigurationDto(null, tenantConfiguration));
        stadtbezirkService = new StadtbezirkService(stadtbezirkRepository, stadtbezirksviertelRepository, stadtbezirkMapper, stadtbezirksviertelMapper,
                configurationService);
    }

    @Test
    void testGetStadtbezirkByStadt_returnsMappedStadtbezirke() {
        final String stadt = "München";
        final List<StadtbezirkEntity> entities = List.of(new StadtbezirkEntity());
        final List<StadtbezirkDto> expected = List.of(new StadtbezirkDto());
        when(stadtbezirkRepository.findByStadt(stadt)).thenReturn(entities);
        when(stadtbezirkMapper.entities2Dtos(entities)).thenReturn(expected);
        tenantConfiguration.setCity(stadt);

        final List<StadtbezirkDto> result = stadtbezirkService.getStadtbezirkByStadt(stadt);

        assertThat(result, sameInstance(expected));
        verify(stadtbezirkRepository).findByStadt(stadt);
        verify(stadtbezirkMapper).entities2Dtos(entities);
    }

    @Test
    void testGetGebietseinheiten_returnsMappedGebietseinheiten() {
        final String stadt = "München";
        final List<StadtbezirkEntity> stadtbezirkEntities = List.of(new StadtbezirkEntity());
        final List<StadtbezirkDto> stadtbezirkDtos = List.of(new StadtbezirkDto());
        final List<StadtbezirksviertelEntity> stadtbezirksviertelEntities = List.of(new StadtbezirksviertelEntity());
        final List<StadtbezirksviertelDto> stadtbezirksviertelDtos = List.of(new StadtbezirksviertelDto());
        when(stadtbezirkRepository.findByStadt(stadt)).thenReturn(stadtbezirkEntities);
        when(stadtbezirkMapper.entities2Dtos(stadtbezirkEntities)).thenReturn(stadtbezirkDtos);
        when(stadtbezirksviertelRepository.findAllByStadtbezirk_Stadt(stadt)).thenReturn(stadtbezirksviertelEntities);
        when(stadtbezirksviertelMapper.entities2Dtos(stadtbezirksviertelEntities)).thenReturn(stadtbezirksviertelDtos);
        tenantConfiguration.setCity(stadt);

        final GebietseinheitenDto result = stadtbezirkService.getGebietseinheiten();

        assertThat(result.getStadtbezirke(), sameInstance(stadtbezirkDtos));
        assertThat(result.getStadtbezirksviertel(), sameInstance(stadtbezirksviertelDtos));
        verify(stadtbezirkRepository).findByStadt(stadt);
        verify(stadtbezirkMapper).entities2Dtos(stadtbezirkEntities);
        verify(stadtbezirksviertelRepository).findAllByStadtbezirk_Stadt(stadt);
        verify(stadtbezirksviertelMapper).entities2Dtos(stadtbezirksviertelEntities);
    }

    @Test
    void testGetGebietseinheiten_cityNotConfigured() {
        final String stadt = "München";
        final List<StadtbezirkEntity> stadtbezirkEntities = List.of(new StadtbezirkEntity());
        final List<StadtbezirkDto> stadtbezirkDtos = List.of(new StadtbezirkDto());
        final List<StadtbezirksviertelEntity> stadtbezirksviertelEntities = List.of(new StadtbezirksviertelEntity());
        final List<StadtbezirksviertelDto> stadtbezirksviertelDtos = List.of(new StadtbezirksviertelDto());
        when(stadtbezirkRepository.findByStadt(stadt)).thenReturn(stadtbezirkEntities);
        when(stadtbezirkMapper.entities2Dtos(stadtbezirkEntities)).thenReturn(stadtbezirkDtos);
        when(stadtbezirksviertelRepository.findAllByStadtbezirk_Stadt(stadt)).thenReturn(stadtbezirksviertelEntities);
        when(stadtbezirksviertelMapper.entities2Dtos(stadtbezirksviertelEntities)).thenReturn(stadtbezirksviertelDtos);
        tenantConfiguration.setCity("");

        GebietseinheitenDto result = stadtbezirkService.getGebietseinheiten();

        assertTrue(result.getStadtbezirke().isEmpty());
        assertTrue(result.getStadtbezirksviertel().isEmpty());

        verify(stadtbezirkRepository).findByStadt("");
        verify(stadtbezirksviertelRepository).findAllByStadtbezirk_Stadt("");

    }

    @Test
    void testGetStadtbezirkByStadtAndNummer_returnsMappedStadtbezirk() {
        final String stadt = "München";
        final Integer nummer = 1;
        final StadtbezirkEntity entity = new StadtbezirkEntity();
        final StadtbezirkDto expected = new StadtbezirkDto();
        when(stadtbezirkRepository.findByStadtAndNummer(stadt, nummer)).thenReturn(entity);
        when(stadtbezirkMapper.entity2Dto(entity)).thenReturn(expected);

        final StadtbezirkDto result = stadtbezirkService.getStadtbezirkByStadtAndNummer(stadt, nummer);

        assertThat(result, sameInstance(expected));
        verify(stadtbezirkRepository).findByStadtAndNummer(stadt, nummer);
        verify(stadtbezirkMapper).entity2Dto(entity);
    }

    @Test
    void testGetStadtbezirkName_stadtbezirkExists() {
        final Integer nummer = 1;
        final StadtbezirkEntity entity = new StadtbezirkEntity();
        final StadtbezirkDto stadtbezirk = new StadtbezirkDto();
        stadtbezirk.setName("Altstadt-Lehel");
        when(stadtbezirkRepository.findByStadtAndNummer("München", nummer)).thenReturn(entity);
        when(stadtbezirkMapper.entity2Dto(entity)).thenReturn(stadtbezirk);
        tenantConfiguration.setCity("München");

        assertThat(stadtbezirkService.getStadtbezirkName(nummer), is("Altstadt-Lehel"));
        verify(stadtbezirkRepository).findByStadtAndNummer("München", nummer);
    }

    @Test
    void testGetStadtbezirkName_stadtbezirkDoesNotExist() {
        tenantConfiguration.setCity("München");
        when(stadtbezirkRepository.findByStadtAndNummer("München", 99)).thenReturn(null);
        when(stadtbezirkMapper.entity2Dto(null)).thenReturn(null);

        assertThat(stadtbezirkService.getStadtbezirkName(99), is("Unbekannt"));
        verify(stadtbezirkRepository).findByStadtAndNummer("München", 99);
    }

}
