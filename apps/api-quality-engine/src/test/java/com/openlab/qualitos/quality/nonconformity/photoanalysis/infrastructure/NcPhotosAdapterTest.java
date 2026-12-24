package com.openlab.qualitos.quality.nonconformity.photoanalysis.infrastructure;

import com.openlab.qualitos.quality.authz.application.RecordScope;
import com.openlab.qualitos.quality.authz.domain.Permission;
import com.openlab.qualitos.quality.nonconformity.NcPhoto;
import com.openlab.qualitos.quality.nonconformity.NcPhotoRepository;
import com.openlab.qualitos.quality.nonconformity.NonConformity;
import com.openlab.qualitos.quality.nonconformity.NonConformityRepository;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoNotFoundException;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoRef;
import com.openlab.qualitos.quality.nonconformity.storage.ObjectStorage;
import com.openlab.qualitos.quality.nonconformity.storage.StorageDisabledException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** La photo se lit par le client, l'écart et la portée du lecteur, jamais par son seul identifiant. */
class NcPhotosAdapterTest {

    static final UUID TENANT = UUID.randomUUID();
    static final UUID NC = UUID.randomUUID();
    static final UUID PHOTO = UUID.randomUUID();
    static final UUID REPORTER = UUID.randomUUID();

    final NcPhotoRepository photos = mock(NcPhotoRepository.class);
    final NonConformityRepository ncs = mock(NonConformityRepository.class);
    final RecordScope scope = mock(RecordScope.class);
    final ObjectStorage store = mock(ObjectStorage.class);
    @SuppressWarnings("unchecked")
    final ObjectProvider<ObjectStorage> storage = mock(ObjectProvider.class);
    final NcPhotosAdapter adapter = new NcPhotosAdapter(photos, ncs, scope, storage);

    @BeforeEach
    void setUp() {
        NonConformity nc = new NonConformity();
        nc.setReporterId(REPORTER);
        NcPhoto photo = new NcPhoto();
        photo.setId(PHOTO);
        photo.setContentType("image/png");
        photo.setObjectKey("cle");
        when(ncs.findByIdAndTenantId(NC, TENANT)).thenReturn(Optional.of(nc));
        when(photos.findByIdAndTenantIdAndNcId(PHOTO, TENANT, NC)).thenReturn(Optional.of(photo));
        when(scope.restrictTo(Permission.NC_VIEW_ALL)).thenReturn(Optional.empty());
        when(storage.getIfAvailable()).thenReturn(store);
    }

    @Test
    void la_photo_d_un_ecart_visible_se_lit() {
        when(store.open("cle")).thenReturn(
                new ObjectStorage.StoredContent(new ByteArrayInputStream(new byte[] {7, 8}), null, 2));
        assertThat(adapter.find(TENANT, NC, PHOTO)).contains(new PhotoRef(PHOTO, "image/png"));
        assertThat(adapter.read(TENANT, NC, PHOTO)).containsExactly(7, 8);
    }

    @Test
    void qui_ne_voit_que_ses_ecarts_ne_lit_pas_ceux_des_autres() {
        when(scope.restrictTo(Permission.NC_VIEW_ALL)).thenReturn(Optional.of(REPORTER));
        assertThat(adapter.isVisible(TENANT, NC)).isTrue();

        when(scope.restrictTo(Permission.NC_VIEW_ALL)).thenReturn(Optional.of(UUID.randomUUID()));
        assertThat(adapter.isVisible(TENANT, NC)).isFalse();
        assertThat(adapter.find(TENANT, NC, PHOTO)).isEmpty();
        assertThatThrownBy(() -> adapter.read(TENANT, NC, PHOTO)).isInstanceOf(PhotoNotFoundException.class);
        verifyNoInteractions(store);
    }

    @Test
    void un_autre_client_ne_trouve_rien() {
        assertThat(adapter.isVisible(UUID.randomUUID(), NC)).isFalse();
        assertThat(adapter.find(UUID.randomUUID(), NC, PHOTO)).isEmpty();
    }

    @Test
    void sans_stockage_ou_stockage_coupe_la_lecture_echoue() {
        when(store.open("cle")).thenReturn(new ObjectStorage.StoredContent(new InputStream() {
            @Override
            public int read() throws IOException {
                throw new IOException("coupé");
            }
        }, null, 2));
        assertThatThrownBy(() -> adapter.read(TENANT, NC, PHOTO)).isInstanceOf(UncheckedIOException.class);
        when(storage.getIfAvailable()).thenReturn(null);
        assertThatThrownBy(() -> adapter.read(TENANT, NC, PHOTO)).isInstanceOf(StorageDisabledException.class);
    }
}
