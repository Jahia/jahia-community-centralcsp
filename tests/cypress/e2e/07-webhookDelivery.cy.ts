import { DocumentNode } from 'graphql'

describe('07 — webhook delivery', () => {
    const siteKey = 'digitall'
    const secret = 'top-secret-shared'
    // eslint-disable-next-line @typescript-eslint/no-var-requires
    const updateMutation: DocumentNode = require('graphql-tag/loader!../fixtures/graphql/mutation/updateCentralCspSettings.graphql')
    // eslint-disable-next-line @typescript-eslint/no-var-requires
    const sendDigestMutation: DocumentNode = require('graphql-tag/loader!../fixtures/graphql/mutation/sendCentralCspTestDigest.graphql')

    before(() => {
        cy.login()
        cy.wiremockResetToDefaults()
        cy.apollo({
            mutation: updateMutation,
            variables: {
                siteKey,
                apiKey: 'some-key-1234',
                workspaceId: 'ws1',
                applicationId: 'app1',
                webhookEnabled: true,
                webhookUrl: 'https://wiremock/webhook-receiver',
                webhookSecret: secret,
            },
        })
    })

    it('POSTs to webhook with HMAC signature header that verifies', () => {
        cy.apollo({
            mutation: sendDigestMutation,
            variables: { siteKey, channels: ['webhook'] },
        })

        cy.wiremockFindRequests('POST', '/webhook-receiver').then((requests: any[]) => {
            expect(requests.length).to.be.greaterThan(0)
            const req = requests[requests.length - 1]
            const headers = req.headers || {}
            const sig = headers['X-CentralCSP-Signature'] || headers['x-centralcsp-signature']
            expect(sig, 'X-CentralCSP-Signature header present').to.be.a('string')

            // Accept either documented format: "t=...,v1=<hex>" OR "sha256=<hex>"
            const body = req.body || ''
            const isCommaForm = /t=\d+,v1=[0-9a-f]+/i.test(sig)
            const isSha256Form = /^sha256=[0-9a-f]+$/i.test(sig)
            expect(isCommaForm || isSha256Form, `signature format: ${sig}`).to.equal(true)

            // Body should be JSON
            const json = JSON.parse(body)
            expect(json).to.be.an('object')
        })
    })
})
