import { DocumentNode } from 'graphql'

describe('11 — API key probe on save', () => {
    const siteKey = 'digitall'
    // eslint-disable-next-line @typescript-eslint/no-var-requires
    const updateMutation: DocumentNode = require('graphql-tag/loader!../fixtures/graphql/mutation/updateCentralCspSettings.graphql')
    // eslint-disable-next-line @typescript-eslint/no-var-requires
    const settingsQuery: DocumentNode = require('graphql-tag/loader!../fixtures/graphql/query/getCentralCspSettings.graphql')

    beforeEach(() => {
        cy.login()
        cy.wiremockResetToDefaults()
    })

    it('rejects when /workspaces returns 401; existing key unchanged', () => {
        // Make /workspaces return 401
        cy.wiremockStub({
            priority: 1,
            request: { method: 'GET', urlPath: '/workspaces' },
            response: { status: 401, body: 'unauthorized' },
        })

        cy.apollo({ query: settingsQuery, variables: { siteKey } }).then((before: any) => {
            const beforeMask = before.data.centralCspSettings.apiKeyMasked

            cy.apollo({
                mutation: updateMutation,
                variables: { siteKey, apiKey: 'rejected-key-9999' },
                errorPolicy: 'all',
            }).then((res: any) => {
                const codes = (res.errors || []).map((e: any) => e?.extensions?.code)
                expect(codes).to.include('INVALID_API_KEY')
            })

            cy.apollo({ query: settingsQuery, variables: { siteKey } })
                .its('data.centralCspSettings.apiKeyMasked')
                .should((after: any) => expect(after).to.equal(beforeMask))
        })
    })

    it('succeeds when /workspaces returns 200; apiKeyValidationStatus is OK', () => {
        cy.apollo({
            mutation: updateMutation,
            variables: { siteKey, apiKey: 'accepted-key-1234' },
        }).then((res: any) => {
            const s = res.data.updateCentralCspSettings
            expect(s.hasApiKey).to.equal(true)
            expect(s.apiKeyValidationStatus).to.equal('OK')
        })
    })
})
