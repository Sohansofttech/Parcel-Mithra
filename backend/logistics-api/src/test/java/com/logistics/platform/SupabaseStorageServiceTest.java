package com.logistics.platform;

import com.logistics.platform.storage.SupabaseStorageProperties;
import com.logistics.platform.storage.SupabaseStorageService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SupabaseStorageServiceTest {

    @Test
    void storageServiceReportsUnconfiguredWhenEnvIsBlank() {
        SupabaseStorageProperties props = new SupabaseStorageProperties();
        SupabaseStorageService service = new SupabaseStorageService(props);
        assertFalse(service.isConfigured());
        assertThrows(IllegalStateException.class, () -> service.createSignedUploadUrl("drivers/u1/kyc/id.pdf"));
    }

    @Test
    void buildsScopedDriverAndVehiclePathsAndBlocksTraversal() {
        SupabaseStorageProperties props = new SupabaseStorageProperties();
        props.setUrl("https://example.supabase.co");
        props.setServiceRoleKey("test-key");
        SupabaseStorageService service = new SupabaseStorageService(props);

        assertTrue(service.isConfigured());
        assertEquals("drivers/drv-1/license/dl.pdf",
                service.buildDriverDocumentPath("drv-1", "license", "dl.pdf"));
        assertEquals("vehicles/veh-1/rc/rc.pdf",
                service.buildVehicleDocumentPath("veh-1", "rc", "rc.pdf"));

        assertThrows(IllegalArgumentException.class,
                () -> service.buildDriverDocumentPath("../etc", "license", "dl.pdf"));
        assertThrows(IllegalArgumentException.class,
                () -> service.buildVehicleDocumentPath("veh-1", "rc/nested", "rc.pdf"));
    }
}
