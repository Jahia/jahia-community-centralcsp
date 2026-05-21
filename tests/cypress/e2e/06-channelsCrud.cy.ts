import { DocumentNode } from 'graphql'

describe('06 — channels CRUD', () => {
    const siteKey = 'digitall'
    // eslint-disable-next-line @typescript-eslint/no-var-requires
    const updateMutation: DocumentNode = require('graphql-tag/loader!../fixtures/graphql/mutation/updateCentralCspSettings.graphql')
    // eslint-disable-next-line @typescript-eslint/no-var-requires
    const settingsQuery: DocumentNode = require('graphql-tag/loader!../fixtures/graphql/query/getCentralCspSettings.graphql')

    before(() => {
        cy.login()
        cy.wiremockResetToDefaults()
    })

    it('enables webhook + slack; secrets never returned; mask returned; hasWebhookSecret flips to true', () => {
        cy.apollo({
            mutation: updateMutation,
            variables: {
                siteKey,
                webhookEnabled: true,
                webhookUrl: 'https://wiremock/webhook-receiver',
                webhookSecret: 'totally-secret-shhh',
                slackEnabled: true,
                slackWebhookUrl: 'https://hooks.slack.com/services/TXX/BYY/zzzz1234',
            },
        }).then((res: any) => {
            const s = res.data.updateCentralCspSettings
            expect(s.webhookEnabled).to.equal(true)
            expect(s.slackEnabled).to.equal(true)
            expect(s.hasWebhookSecret).to.equal(true)
            // Secret must never come back, nor the raw URL
            const txt = JSON.stringify(s)
            expect(txt).to.not.contain('totally-secret-shhh')
            // The raw secret-bearing part of the slack URL must not be present
            expect(txt).to.not.contain('zzzz1234')
            expect(s.webhookUrlMask).to.be.a('string').and.not.empty
            expect(s.slackWebhookUrlMask).to.be.a('string').and.not.empty
        })

        cy.apollo({ query: settingsQuery, variables: { siteKey } })
            .its('data.centralCspSettings')
            .should((s: any) => {
                expect(s.hasWebhookSecret).to.equal(true)
                expect(JSON.stringify(s)).to.not.contain('totally-secret-shhh')
            })
    })

    it('rejects http:// webhook URL and non-slack-hooks slack URL with WEBHOOK_URL_NOT_ALLOWED', () => {
        cy.apollo({
            mutation: updateMutation,
            variables: {
                siteKey,
                webhookEnabled: true,
                webhookUrl: 'http://example.com/wh',
            },
            errorPolicy: 'all',
        }).then((res: any) => {
            const codes = (res.errors || []).map((e: any) => e?.extensions?.code)
            expect(codes).to.include('WEBHOOK_URL_NOT_ALLOWED')
        })

        cy.apollo({
            mutation: updateMutation,
            variables: {
                siteKey,
                slackEnabled: true,
                slackWebhookUrl: 'https://example.com/not-slack',
            },
            errorPolicy: 'all',
        }).then((res: any) => {
            const codes = (res.errors || []).map((e: any) => e?.extensions?.code)
            expect(codes).to.include('WEBHOOK_URL_NOT_ALLOWED')
        })
    })
})
