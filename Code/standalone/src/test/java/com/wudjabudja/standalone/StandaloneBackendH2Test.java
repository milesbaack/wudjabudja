package com.wudjabudja.standalone;

import com.wudjabudja.wudjabudja_backend.WudjabudjaBackendApplication;
import com.wudjabudja.wudjabudja_backend.dto.AddParticipantRequest;
import com.wudjabudja.wudjabudja_backend.dto.Itinerary;
import com.wudjabudja.wudjabudja_backend.dto.ItineraryResponse;
import com.wudjabudja.wudjabudja_backend.dto.ParticipantResponse;
import com.wudjabudja.wudjabudja_backend.dto.TripBriefing;
import com.wudjabudja.wudjabudja_backend.dto.TripRequest;
import com.wudjabudja.wudjabudja_backend.dto.VoteSubmissionRequest;
import com.wudjabudja.wudjabudja_backend.dto.VoteWinnerResponse;
import com.wudjabudja.wudjabudja_backend.model.Trip;
import com.wudjabudja.wudjabudja_backend.model.TripRepository;
import com.wudjabudja.wudjabudja_backend.model.UserPreference;
import com.wudjabudja.wudjabudja_backend.model.UserPreferenceRepository;
import com.wudjabudja.wudjabudja_backend.service.ItineraryStore;
import com.wudjabudja.wudjabudja_backend.service.ParticipantService;
import com.wudjabudja.wudjabudja_backend.service.TripService;
import com.wudjabudja.wudjabudja_backend.service.VoteService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(
        classes = {WudjabudjaBackendApplication.class, StandaloneDataInitializer.class},
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT
)
@ActiveProfiles("standalone")
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:wudjabudja_test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.sql.init.mode=always",
        "spring.sql.init.schema-locations=classpath:standalone-schema.sql"
})
class StandaloneBackendH2Test {

    @Autowired private TripService tripService;
    @Autowired private TripRepository tripRepository;
    @Autowired private ParticipantService participantService;
    @Autowired private UserPreferenceRepository preferenceRepository;
    @Autowired private ItineraryStore itineraryStore;
    @Autowired private VoteService voteService;

    @Test
    void fullTripLifecycleWorksOnEmbeddedH2() {
        // 1. Create a trip as auto-seeded user 1
        Trip trip = tripService.create(new TripRequest(
                "Kyoto Autumn Adventure",
                "Kyoto, Japan",
                "2026-10-10",
                "2026-10-12",
                "friends_trip",
                new BigDecimal("2400.00")
        ));
        assertNotNull(trip.getId());

        // 2. Add a second participant
        ParticipantResponse friend = participantService.addByEmail(
                trip.getId(), new AddParticipantRequest("alex@example.com", "Alex Chen"));
        assertNotNull(friend.userId());
        assertTrue(friend.userId() >= 2L);

        // 3. Save preferences with JSON budgets & interests
        UserPreference pref = new UserPreference();
        pref.setTripId(trip.getId());
        pref.setUserId(1L);
        pref.setWakeTime(LocalTime.of(8, 30));
        pref.setExperienceLevel("intermediate");
        pref.setMaxRadiusMiles(12);
        pref.setCategoricalBudgets(Map.of("food", 400.0, "activities", 500.0));
        pref.setPerBlockCapUsd(new BigDecimal("85.00"));
        pref.setInterests(List.of("food", "culture", "outdoors"));
        preferenceRepository.save(pref);

        UserPreference loadedPref = preferenceRepository.findByTripIdAndUserId(trip.getId(), 1L).orElseThrow();
        assertEquals(3, loadedPref.getInterests().size());

        // 4. Save an itinerary with long TEXT fields and JSON subgroup_participants
        String longDesc = "A".repeat(400);
        Itinerary itinerary = new Itinerary(List.of(
                new Itinerary.Day(
                        "2026-10-10",
                        List.of(new Itinerary.Block(
                                "morning",
                                List.of(new Itinerary.Subgroup(
                                        List.of(1L, friend.userId()),
                                        null,
                                        List.of(
                                                new Itinerary.Option("Fushimi Inari", longDesc, "culture", "Fushimi",
                                                        "09:00", "11:30", new BigDecimal("10.00"), "Fits culture fans"),
                                                new Itinerary.Option("Nishiki Market", longDesc, "food", "Downtown",
                                                        "09:30", "11:30", new BigDecimal("25.00"), "Great local food"),
                                                new Itinerary.Option("Philosopher's Path", longDesc, "outdoors", "Higashiyama",
                                                        "09:00", "11:00", new BigDecimal("0.00"), "Free scenic walk")
                                        )
                                ))
                        ))
                )
        ));
        ItineraryResponse savedItinerary = itineraryStore.replaceForTrip(trip.getId(), itinerary);
        List<ItineraryResponse.Option> savedOptions = savedItinerary.days().get(0).blocks().get(0).subgroups().get(0).options();
        assertEquals(3, savedOptions.size());

        // 5. Submit Borda votes and tally winners
        List<VoteWinnerResponse> winners = voteService.submitVotes(trip.getId(), new VoteSubmissionRequest(
                1L,
                List.of(
                        new VoteSubmissionRequest.RankingItem(savedOptions.get(1).id(), 1),
                        new VoteSubmissionRequest.RankingItem(savedOptions.get(0).id(), 2),
                        new VoteSubmissionRequest.RankingItem(savedOptions.get(2).id(), 3)
                )
        ));
        assertEquals(1, winners.size());
        assertEquals("Nishiki Market", winners.get(0).title());

        // 6. Save and reload JSON TripBriefing on Trip
        TripBriefing briefing = new TripBriefing(
                List.of(new TripBriefing.CustomTip("Bowing", "A polite nod is customary.")),
                new TripBriefing.LanguageGuide("Japanese", List.of(new TripBriefing.Phrase("Arigatou", "Thank you"))),
                "Cool and crisp 15-20C",
                List.of(new TripBriefing.PackingItem("Light jacket", "Cool evenings")),
                List.of("Kyoto was Japan's imperial capital for over 1,000 years."),
                new TripBriefing.SeasonAdvisory("moderate", "Autumn foliage season"),
                List.of(new TripBriefing.SouvenirIdea(1L, "Matcha tin from Uji", new BigDecimal("18.00")))
        );
        trip.setBriefingData(briefing);
        tripRepository.save(trip);

        Trip reloadedTrip = tripRepository.findById(trip.getId()).orElseThrow();
        assertNotNull(reloadedTrip.getBriefingData());
        assertEquals("Japanese", reloadedTrip.getBriefingData().language().primaryLanguage());
    }
}
