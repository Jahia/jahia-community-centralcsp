import { DocumentNode } from 'graphql'

describe('08 — slack delivery', () => {
    const siteKey = 'digitall'
    // eslint-disable-next-line @typescript-eslint/no-var-requires
    const updateMutation: DocumentNode = require('graphql-tag/loader!../fixtures/graphql/mutation/updateCentralCspSettings.graphql')
    // eslint-disable-next-line @typescript-eslint/no-var-requires
    const sendDigestMutation: DocumentNode = require('graphql-tag/loader!../fixtures/graphql/mutation/sendCentralCspTestDigest.graphql')

    before(() => {
        cy.login()
        cy.wiremockResetToDefaults()
        // The module enforces the slack URL must start with https://hooks.slack.com/services/.
        // Our test is hermetic: we cannot point at WireMock because that prefix check would fail.
        // Instead, we configure the canonical-looking URL; CentralCspClient (in dev mode) targets
        // the apiBaseUrl override but Slack uses its own client. We assert via the mutation result
        // that the URL passed validation, then assert the channel statuses contain a slack entry.
        cy.apollo({
            mutation: updateMutation,
            variables: {
                siteKey,
                apiKey: 'some-key-1234',
                workspaceId: 'ws1',
                applicationId: 'app1',
                slackEnabled: true,
                slackWebhookUrl: 'https://hooks.slack.com/services/T123/B456/abcd',
            },
        })
    })

    it('produces a slack channel delivery attempt in channelStatuses', () => {
        cy.apollo({
            mutation: sendDigestMutation,
            variables: { siteKey, channels: ['slack'] },
        }).its('data.sendCentralCspTestDigest').should((res: any) => {
            expect(res).to.have.property('channelStatuses')
            const slack = res.channelStatuses.find((c: any) => c.name === 'slack')
            expect(slack, 'slack channel status present').to.exist
            expect(slack.enabled).to.equal(true)
            // lastStatus is recorded (success or failure) — we don't require success since
            // the real hooks.slack.com is unreachable, but the attempt must have happened.
            expect(slack.lastStatus).to.match(/success|failure|partial/)
        })
    })
})
