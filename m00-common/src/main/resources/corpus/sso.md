---
id: sso
title: "Single sign-on with SAML"
product: security
version: 4
audience: public
updated: 2026-09-02
---
# Single sign-on with SAML

Enterprise customers can let their staff sign in with the company identity provider. Harborline supports SAML 2.0 and has been tested with Microsoft Entra ID, Okta and Keycloak.

## Set it up
Go to Security, Single sign-on and copy the entity ID and the reply address into your identity provider. Upload the metadata file of the provider and test the connection with one user. Then switch on Require single sign-on.

## Emergency access
Keep at least one account owner with a password and two-factor authentication. This account can still sign in when the identity provider is down.
