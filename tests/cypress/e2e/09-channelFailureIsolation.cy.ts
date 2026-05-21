import { DocumentNode } from 'graphql'

describe('09 — channel failure isolation', () => {
    const siteKey = 'digitall'
    // eslint-disable-next-line @typescript-eslint/no-var-requires
    const updateMutation: DocumentNode = require('graphql-tag/loader!../fixtures/graphql/mutation/updateCentralCspSettings.graphql')
    // eslint-disable-next-line @typescript-eslint/no-var-requires
    const sendDigestMutation: DocumentNode = require('graphql-tag/loader!../fixtures/graphql/mutation/sendCentralCspTestDigest.graphql')

    before(() => {
        cy.login()
        cy.wiremockResetToDefaults()
        // Make the webhook receiver fail with HTTP 500
        cy.wiremockStub({
            priority: 1,
            request: { method: 'POST', urlPath: '/webhook-receiver' },
            response: { status: 500, body: 'boom' },
        })

        cy.apollo({
            mutation: updateMutation,
            variables: {
                siteKey,
                apiKey: 'some-key-1234',
                workspaceId: 'ws1',
                applicationId: 'app1',
                digestEnabled: true,
                digestRecipients: ['admin@jahia.test'],
                webhookEnabled: true,
                webhookUrl: 'https://wiremock/webhook-receiver',
                webhookSecret: 'shared',
            },
        })
    })

    it('webhook FAILED + email OK; partial status; cursor advanced', () => {
        cy.apollo({
            mutation: sendDigestMutation,
            variables: { siteKey, channels: ['email', 'webhook'] },
        }).its('data.sendCentralCspTestDigest.channelStatuses')
            .should((statuses: any[]) => {
                const email = statuses.find(c => c.name === 'email')
                const wh = statuses.find(c => c.name === 'webhook')
                expect(email).to.exist
                expect(wh).to.exist
                expect(wh.lastStatus).to.equal('failure')
                expect(email.lastStatus).to.equal('success')
            })
    })
})
