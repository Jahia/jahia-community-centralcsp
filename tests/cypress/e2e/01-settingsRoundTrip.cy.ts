import { DocumentNode } from 'graphql'

describe('01 - settings round trip', () => {
    const siteKey = 'digitall'
    // eslint-disable-next-line @typescript-eslint/no-var-requires
    const updateMutation: DocumentNode = require('graphql-tag/loader!../fixtures/graphql/mutation/updateCentralCspSettings.graphql')
    // eslint-disable-next-line @typescript-eslint/no-var-requires
    const settingsQuery: DocumentNode = require('graphql-tag/loader!../fixtures/graphql/query/getCentralCspSettings.graphql')

    before(() => {
        cy.login()
        cy.wiremockResetToDefaults()
    })

    it('persists apiKeyMasked + applicationId; never echoes secret', () => {
        cy.apollo({
            mutation: updateMutation,
            variables: {
                siteKey,
                apiKey: 'top-secret-key-12345',
                workspaceId: 'ws1',
                workspaceName: 'Demo Workspace',
                applicationId: 'app1',
                applicationName: 'Demo App',
            },
        }).then((res: any) => {
            const s = res.data.updateCentralCspSettings
            expect(s.hasApiKey).to.equal(true)
            expect(s.apiKeyMasked).to.match(/^\*+2345$/)
            // The raw key must never be echoed back anywhere
            expect(JSON.stringify(s)).to.not.contain('top-secret-key-12345')
        })

        cy.apollo({ query: settingsQuery, variables: { siteKey } })
            .its('data.centralCspSettings')
            .should((s: any) => {
                expect(s.applicationId).to.equal('app1')
                expect(s.applicationName).to.equal('Demo App')
                expect(s.hasApiKey).to.equal(true)
                expect(s.apiKeyMasked).to.match(/^\*+2345$/)
                expect(JSON.stringify(s)).to.not.contain('top-secret-key-12345')
            })
    })
})
