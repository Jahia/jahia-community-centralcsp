// Helpers to control the WireMock container from inside Cypress tests.
//
// Cypress runs in the docker network where WireMock is reachable at http://wiremock:18080.
// All admin endpoints are documented at https://wiremock.org/docs/standalone/admin-api-reference/.

const WIREMOCK_URL = Cypress.env('WIREMOCK_URL') || 'http://wiremock:18080';

/**
 * Reset all stubs back to the default mappings (those mounted from cypress/fixtures/wiremock/mappings)
 * and clear request journal.
 */
Cypress.Commands.add('wiremockResetToDefaults', () => {
    return cy.request('POST', `${WIREMOCK_URL}/__admin/mappings/reset`).then(() =>
        cy.request('DELETE', `${WIREMOCK_URL}/__admin/requests`)
    );
});

/** Add (override) a stub. Returns the stub id so tests can clean up. */
Cypress.Commands.add('wiremockStub', stub => {
    return cy.request('POST', `${WIREMOCK_URL}/__admin/mappings`, stub).then(r => r.body.id);
});

/** Find requests that were sent to a given path; returns array of received requests. */
Cypress.Commands.add('wiremockFindRequests', (method, urlPathPattern) => {
    return cy.request('POST', `${WIREMOCK_URL}/__admin/requests/find`, {
        method,
        urlPathPattern
    }).then(r => r.body.requests || []);
});

/** Count requests to a path. */
Cypress.Commands.add('wiremockCount', (method, urlPathPattern) => {
    return cy.request('POST', `${WIREMOCK_URL}/__admin/requests/count`, {
        method,
        urlPathPattern
    }).then(r => r.body.count);
});

module.exports = { WIREMOCK_URL };
