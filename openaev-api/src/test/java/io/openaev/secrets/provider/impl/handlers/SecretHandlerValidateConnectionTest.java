package io.openaev.secrets.provider.impl.handlers;

import static io.openaev.secrets.provider.SecretConnectionResult.OUTCOME.ACTIVE;
import static io.openaev.secrets.provider.SecretConnectionResult.OUTCOME.UNSUPPORTED;
import static io.openaev.utils.fixtures.SecretStoreRequestFixture.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import io.openaev.database.model.*;
import io.openaev.secrets.provider.SecretConnectionResult;
import io.openaev.secrets.provider.impl.validators.AzureCredentialConnectivityCheck;
import io.openaev.secrets.provider.impl.validators.GcpCredentialConnectivityCheck;
import io.openaev.service.connector_instances.NativeEncryptionService;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Unit tests for the {@code validateConnection} side of the secret handlers.
 *
 * <p>Kept separate from the existing {@code Azure*HandlerTest} integration classes on purpose: the
 * point here is to prove the handler DELEGATES correctly (and decrypts before delegating), which
 * needs a mocked validator, not a Spring context.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("SecretHandler validateConnection tests")
class SecretHandlerValidateConnectionTest {

  private static final String ENCRYPTED_CLIENT_SECRET = "encrypted-azureClientSecret";
  private static final String ENCRYPTED_OAUTH_CLIENT_SECRET = "encrypted-gcpOauthClientSecret";
  private static final String ENCRYPTED_OAUTH_REFRESH_TOKEN = "encrypted-gcpOauthRefreshToken";

  @Nested
  @DisplayName("Azure service principal handler")
  class AzureServicePrincipal {

    @Mock private AzureCredentialConnectivityCheck azureCredentialConnectivityCheck;
    @Mock private NativeEncryptionService nativeEncryptionService;

    private AzureServicePrincipalHandler handler;

    @BeforeEach
    void setUp() {
      handler =
          new AzureServicePrincipalHandler(
              nativeEncryptionService, azureCredentialConnectivityCheck);
    }

    @Test
    @DisplayName("The stored client secret is decrypted before it reaches the validator")
    void given_servicePrincipalSecret_should_decryptThenDelegate() {
      // Arrange
      AzureServicePrincipalSecret secret = new AzureServicePrincipalSecret();
      secret.setAzureEnvironment(AZURE_ENVIRONMENT);
      secret.setAzureTenantId(AZURE_TENANT_ID);
      secret.setAzureClientId(AZURE_CLIENT_ID);
      secret.setAzureClientSecret(ENCRYPTED_CLIENT_SECRET);
      secret.setAzureSubscriptionId(AZURE_SUBSCRIPTION_ID);
      when(nativeEncryptionService.decrypt(ENCRYPTED_CLIENT_SECRET))
          .thenReturn(AZURE_CLIENT_SECRET);
      when(azureCredentialConnectivityCheck.validateServicePrincipal(
              any(), any(), any(), any(), any()))
          .thenReturn(SecretConnectionResult.active());

      // Act
      SecretConnectionResult result = handler.validateConnection(secret);

      // Assert
      assertThat(result.outcome()).isEqualTo(ACTIVE);
      verify(nativeEncryptionService).decrypt(ENCRYPTED_CLIENT_SECRET);
      verify(azureCredentialConnectivityCheck)
          .validateServicePrincipal(
              eq(AZURE_ENVIRONMENT),
              eq(AZURE_TENANT_ID),
              eq(AZURE_CLIENT_ID),
              // The plaintext, never the stored ciphertext.
              eq(AZURE_CLIENT_SECRET),
              eq(AZURE_SUBSCRIPTION_ID));
    }

    @Test
    @DisplayName("A secret of another type is rejected instead of being probed")
    void given_wrongSecretType_should_throw() {
      // Arrange
      HashSecret wrongType = new HashSecret();

      // Act & Assert
      assertThatThrownBy(() -> handler.validateConnection(wrongType))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("AZURE_SERVICE_PRINCIPAL");
      verifyNoInteractions(azureCredentialConnectivityCheck);
    }
  }

  @Nested
  @DisplayName("Azure managed identity handler")
  class AzureManagedIdentity {

    @Mock private AzureCredentialConnectivityCheck azureCredentialConnectivityCheck;

    private AzureManagedIdentityHandler handler;

    @BeforeEach
    void setUp() {
      handler = new AzureManagedIdentityHandler(azureCredentialConnectivityCheck);
    }

    @Test
    @DisplayName("A user-assigned identity is delegated with its client id")
    void given_userAssignedIdentity_should_delegateWithClientId() {
      // Arrange
      AzureManagedIdentitySecret secret = new AzureManagedIdentitySecret();
      secret.setAzureEnvironment(AZURE_ENVIRONMENT);
      secret.setAzureClientId(AZURE_CLIENT_ID);
      secret.setAzureSubscriptionId(AZURE_SUBSCRIPTION_ID);
      when(azureCredentialConnectivityCheck.validateManagedIdentity(any(), any(), any()))
          .thenReturn(SecretConnectionResult.active());

      // Act
      SecretConnectionResult result = handler.validateConnection(secret);

      // Assert
      assertThat(result.outcome()).isEqualTo(ACTIVE);
      verify(azureCredentialConnectivityCheck)
          .validateManagedIdentity(
              eq(AZURE_ENVIRONMENT), eq(AZURE_CLIENT_ID), eq(AZURE_SUBSCRIPTION_ID));
    }

    @Test
    @DisplayName("A system-assigned identity is delegated without a client id")
    void given_systemAssignedIdentity_should_delegateWithoutClientId() {
      // Arrange — no client id and no subscription is the system-assigned shape.
      AzureManagedIdentitySecret secret = new AzureManagedIdentitySecret();
      secret.setAzureEnvironment(AZURE_ENVIRONMENT);
      when(azureCredentialConnectivityCheck.validateManagedIdentity(any(), any(), any()))
          .thenReturn(SecretConnectionResult.active());

      // Act
      handler.validateConnection(secret);

      // Assert
      verify(azureCredentialConnectivityCheck)
          .validateManagedIdentity(eq(AZURE_ENVIRONMENT), isNull(), isNull());
    }

    @Test
    @DisplayName("A secret of another type is rejected instead of being probed")
    void given_wrongSecretType_should_throw() {
      // Arrange
      AzureServicePrincipalSecret wrongType = new AzureServicePrincipalSecret();

      // Act & Assert
      assertThatThrownBy(() -> handler.validateConnection(wrongType))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("AZURE_MANAGED_IDENTITY");
      verifyNoInteractions(azureCredentialConnectivityCheck);
    }
  }

  @Nested
  @DisplayName("GCP service account handler")
  class GcpServiceAccount {

    @Mock private GcpCredentialConnectivityCheck gcpCredentialConnectivityCheck;
    @Mock private NativeEncryptionService nativeEncryptionService;

    private GcpServiceAccountHandler handler;

    @BeforeEach
    void setUp() {
      handler =
          new GcpServiceAccountHandler(nativeEncryptionService, gcpCredentialConnectivityCheck);
    }

    @Test
    @DisplayName("The stored key file is decrypted before it reaches the validator")
    void given_serviceAccountSecret_should_decryptThenDelegate() {
      // Arrange
      byte[] encryptedKey = "encrypted-key".getBytes(StandardCharsets.UTF_8);
      byte[] plaintextKey = GCP_PRIVATE_KEY_JSON.getBytes(StandardCharsets.UTF_8);
      GcpServiceAccountSecret secret = new GcpServiceAccountSecret();
      secret.setScope(GCP_SCOPE);
      secret.setProjectId(GCP_PROJECT_ID);
      secret.setPrivateKeyJson(encryptedKey);
      when(nativeEncryptionService.decrypt(encryptedKey)).thenReturn(plaintextKey);
      when(gcpCredentialConnectivityCheck.validateServiceAccount(any(), any(), any()))
          .thenReturn(SecretConnectionResult.active());

      // Act
      SecretConnectionResult result = handler.validateConnection(secret);

      // Assert
      assertThat(result.outcome()).isEqualTo(ACTIVE);
      verify(gcpCredentialConnectivityCheck)
          // The plaintext, never the stored ciphertext.
          .validateServiceAccount(eq(plaintextKey), eq(GCP_SCOPE), eq(GCP_PROJECT_ID));
    }

    @Test
    @DisplayName("A secret of another type is rejected instead of being probed")
    void given_wrongSecretType_should_throw() {
      // Arrange
      GcpOAuth2Secret wrongType = new GcpOAuth2Secret();

      // Act & Assert
      assertThatThrownBy(() -> handler.validateConnection(wrongType))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("GCP_SERVICE_ACCOUNT");
      verifyNoInteractions(gcpCredentialConnectivityCheck);
    }
  }

  @Nested
  @DisplayName("GCP OAuth2 handler")
  class GcpOAuth2 {

    @Mock private GcpCredentialConnectivityCheck gcpCredentialConnectivityCheck;
    @Mock private NativeEncryptionService nativeEncryptionService;

    private GcpOAuth2Handler handler;

    @BeforeEach
    void setUp() {
      handler = new GcpOAuth2Handler(nativeEncryptionService, gcpCredentialConnectivityCheck);
    }

    @Test
    @DisplayName("The client secret and the refresh token are decrypted before delegating")
    void given_oauth2Secret_should_decryptThenDelegate() {
      // Arrange
      GcpOAuth2Secret secret = new GcpOAuth2Secret();
      secret.setScope(GCP_SCOPE);
      secret.setProjectId(GCP_PROJECT_ID);
      secret.setOauthClientId(GCP_OAUTH_CLIENT_ID);
      secret.setOauthClientSecret(ENCRYPTED_OAUTH_CLIENT_SECRET);
      secret.setOauthRefreshToken(ENCRYPTED_OAUTH_REFRESH_TOKEN);
      when(nativeEncryptionService.decrypt(ENCRYPTED_OAUTH_CLIENT_SECRET))
          .thenReturn(GCP_OAUTH_CLIENT_SECRET);
      when(nativeEncryptionService.decrypt(ENCRYPTED_OAUTH_REFRESH_TOKEN))
          .thenReturn(GCP_OAUTH_REFRESH_TOKEN);
      when(gcpCredentialConnectivityCheck.validateOAuth2(any(), any(), any(), any(), any()))
          .thenReturn(SecretConnectionResult.active());

      // Act
      SecretConnectionResult result = handler.validateConnection(secret);

      // Assert
      assertThat(result.outcome()).isEqualTo(ACTIVE);
      verify(gcpCredentialConnectivityCheck)
          .validateOAuth2(
              eq(GCP_OAUTH_CLIENT_ID),
              // The plaintexts, never the stored ciphertexts.
              eq(GCP_OAUTH_CLIENT_SECRET),
              eq(GCP_OAUTH_REFRESH_TOKEN),
              eq(GCP_SCOPE),
              eq(GCP_PROJECT_ID));
    }

    @Test
    @DisplayName("A secret of another type is rejected instead of being probed")
    void given_wrongSecretType_should_throw() {
      // Arrange
      GcpServiceAccountSecret wrongType = new GcpServiceAccountSecret();

      // Act & Assert
      assertThatThrownBy(() -> handler.validateConnection(wrongType))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("GCP_OAUTH2");
      verifyNoInteractions(gcpCredentialConnectivityCheck);
    }
  }

  @Nested
  @DisplayName("Handlers with no remote counterpart")
  class NonValidatingHandlers {

    @Test
    @DisplayName("A hash handler reports the check as unsupported through the interface default")
    void given_hashHandler_should_returnUnsupported() {
      // Arrange — the default must keep working with zero code in the handler. The encryption
      // service is irrelevant here: validateConnection never touches it.
      SecretHandler handler = new HashHandler(null);

      // Act
      SecretConnectionResult result = handler.validateConnection(new HashSecret());

      // Assert
      assertThat(result.outcome()).isEqualTo(UNSUPPORTED);
      // Unsupported is not "verified": the reference must not be stamped.
      assertThat(result.wasChecked()).isFalse();
      assertThat(result.statusToPersist()).isEmpty();
    }

    @Test
    @DisplayName("A username/password handler reports the check as unsupported")
    void given_usernamePasswordHandler_should_returnUnsupported() {
      // Arrange
      SecretHandler handler = new UsernamePasswordHandler(null);

      // Act
      SecretConnectionResult result = handler.validateConnection(new UsernamePasswordSecret());

      // Assert
      assertThat(result.outcome()).isEqualTo(UNSUPPORTED);
      assertThat(result.wasChecked()).isFalse();
    }
  }
}
