import { DocumentNode } from 'graphql'

describe('03 - application picker', () => {
    const siteKey = 'digitall'
    // eslint-disable-next-line @typescript-eslint/no-var-requires
    const updateMutation: DocumentNode = require('graphql-tag/loader!../fixtures/graphql/mutation/updateCentralCspSettings.graphql')
    // eslint-disable-next-line @typescript-eslint/no-var-requires
    const wsQuery: DocumentNode = require('graphql-tag/loader!../fixtures/graphql/query/getCentralCspWorkspaces.graphql')
    // eslint-disable-next-line @typescript-eslint/no-var-requires
    const appsQuery: DocumentNode = require('graphql-tag/loader!../fixtures/graphql/query/getCentralCspApplications.graphql')

    before(() => {
        cy.login()
        cy.wiremockResetToDefaults()
        cy.apollo({
            mutation: updateMutation,
            variables: { siteKey, apiKey: 'some-key-1234' },
        })
    })

    it('lists workspaces and applications from WireMock, then persists the selection', () => {
        cy.apollo({ query: wsQuery, variables: { siteKey } })
            .its('data.centralCspWorkspaces')
            .should((ws: any[]) => {
                expect(ws).to.have.length.greaterThan(0)
                expect(ws[0].id).to.equal('ws1')
                expect(ws[0].name).to.equal('Demo Workspace')
            })

        cy.apollo({ query: appsQuery, variables: { siteKey, workspaceId: 'ws1' } })
            .its('data.centralCspApplications')
            .should((apps: any[]) => {
                expect(apps).to.have.length.greaterThan(0)
                expect(apps[0].id).to.equal('app1')
                expect(apps[0].name).to.equal('Demo App')
            })

        cy.apollo({
            mutation: updateMutation,
            variables: {
                siteKey,
                workspaceId: 'ws1',
                workspaceName: 'Demo Workspace',
                applicationId: 'app1',
                applicationName: 'Demo App',
            },
        }).then((res: any) => {
            const s = res.data.updateCentralCspSettings
            expect(s.workspaceId).to.equal('ws1')
            expect(s.applicationId).to.equal('app1')
            expect(s.applicationName).to.equal('Demo App')
        })
    })
})
