package com.vedant.aiintelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CasinoResearchEngineTest {
    @Test fun onlyAllowlistedHttpsSourcesAreEligible() {
        assertTrue(CasinoResearchEngine.isEligibleSource(
            "https://www.evolution.com/games/rules", CasinoResearchEngine.SourceKind.PROVIDER_RULEBOOK
        ))
        assertTrue(CasinoResearchEngine.isEligibleSource(
            "https://www.gamblingcommission.gov.uk/licensees-and-businesses/remote-gambling", CasinoResearchEngine.SourceKind.REGULATOR
        ))
        assertFalse(CasinoResearchEngine.isEligibleSource(
            "http://evolution.com/rules", CasinoResearchEngine.SourceKind.PROVIDER_RULEBOOK
        ))
        assertFalse(CasinoResearchEngine.isEligibleSource(
            "https://fake-evolution.com/rules", CasinoResearchEngine.SourceKind.PROVIDER_RULEBOOK
        ))
    }

    @Test fun missingEvidenceAlwaysProducesWait() {
        val report = CasinoResearchEngine.assess(
            "Baccarat", "Provider X", "Live Baccarat",
            setOf("deal_sequence", "tie_rule"), emptyList()
        )
        assertEquals(CasinoResearchEngine.ResearchStatus.INCOMPLETE, report.status)
        assertEquals("WAIT", report.decision)
        assertEquals(2, report.missingClaims.size)
    }

    @Test fun conflictingTrustedClaimsAreDetected() {
        val evidence = listOf(
            CasinoResearchEngine.Evidence(
                "tie_rule", "Tie pushes", "https://evolution.com/rules",
                "Provider rules", "Tie is a push.", CasinoResearchEngine.SourceKind.PROVIDER_RULEBOOK
            ),
            CasinoResearchEngine.Evidence(
                "tie_rule", "Tie pays 8:1", "https://playtech.com/rules",
                "Provider rules", "Tie pays 8 to 1.", CasinoResearchEngine.SourceKind.PROVIDER_RULEBOOK
            )
        )
        val report = CasinoResearchEngine.assess(
            "Baccarat", "Provider X", "Live Baccarat", setOf("tie_rule"), evidence
        )
        assertEquals(CasinoResearchEngine.ResearchStatus.CONFLICT, report.status)
        assertEquals("WAIT", report.decision)
        assertTrue(report.claims.single().conflict)
    }

    @Test fun secondaryEvidenceCannotPassAsOfficial() {
        val evidence = listOf(
            CasinoResearchEngine.Evidence(
                "deal_sequence", "Player then banker", "https://randomblog.example/rules",
                "Blog", "A claim from a blog.", CasinoResearchEngine.SourceKind.SECONDARY
            )
        )
        val report = CasinoResearchEngine.assess(
            "Baccarat", "Provider X", "Live Baccarat", setOf("deal_sequence"), evidence
        )
        assertEquals(CasinoResearchEngine.ResearchStatus.INCOMPLETE, report.status)
        assertEquals(1, report.unsupportedEvidenceCount)
    }
}
