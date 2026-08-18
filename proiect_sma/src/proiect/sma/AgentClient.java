package proiect.sma;

import jade.core.Agent;
import jade.core.AID;
import jade.core.behaviours.SimpleBehaviour;
import jade.domain.DFService;
import jade.domain.FIPAAgentManagement.DFAgentDescription;
import jade.domain.FIPAAgentManagement.ServiceDescription;
import jade.domain.FIPAException;
import jade.domain.FIPANames;
import jade.lang.acl.ACLMessage;
import jade.proto.ContractNetInitiator;

import javax.swing.*;
import java.awt.*;
import java.util.ArrayList;
import java.util.Vector;

public class AgentClient extends Agent {
    private String[] order_operations;
    private int currentStep = 0;
    
    private JFrame frame;
    private JTextField txtOperations;
    private JTextArea txtLog;
    private JButton btnSend;

    @Override
    protected void setup() {
        System.out.println("[" + getLocalName() + "] Agentul Client a pornit.");
        
        SwingUtilities.invokeLater(this::createAndShowGUI);
    }

    private void createAndShowGUI() {
        frame = new JFrame("Panel Comenzi Client - " + getLocalName());
        frame.setSize(500, 400);
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setLayout(new BorderLayout());

        JPanel panelTop = new JPanel(new BorderLayout());
        panelTop.setBorder(BorderFactory.createTitledBorder("Introducere Operatii (separate prin virgula)"));
        
        txtOperations = new JTextField("op1, op2, op3, op4"); // predefinit bazat pe cerinte 
        btnSend = new JButton("Trimite Comanda");
        
        panelTop.add(txtOperations, BorderLayout.CENTER);
        panelTop.add(btnSend, BorderLayout.EAST);

        txtLog = new JTextArea();
        txtLog.setEditable(false);
        JScrollPane scrollPane = new JScrollPane(txtLog);

        frame.add(panelTop, BorderLayout.NORTH);
        frame.add(scrollPane, BorderLayout.CENTER);
        frame.setVisible(true);

        btnSend.addActionListener(e -> {
            String input = txtOperations.getText().trim();
            if (!input.isEmpty()) {
                String[] rawOps = input.split(",");
                order_operations = new String[rawOps.length];
                for (int i = 0; i < rawOps.length; i++) {
                    order_operations[i] = rawOps[i].trim();
                }
                
                btnSend.setEnabled(false);
                log("S-a primit o comanda noua secventiala: " + input);
                
                addBehaviour(new AllocationManagerBehaviour());
            }
        });
    }

    private void log(String message) {
        SwingUtilities.invokeLater(() -> txtLog.append(message + "\n"));
    }

    private class AllocationManagerBehaviour extends SimpleBehaviour {
        private boolean isStepRunning = false;

        @Override
        public void action() {
            if (isStepRunning) return;

            if (currentStep >= order_operations.length) {
                log(">>> Toate operatiile din comanda au fost alocate cu succes! <<<");
                btnSend.setEnabled(true);
                return;
            }

            String targetOp = order_operations[currentStep];
            log("\n--- Initiere CNP pentru Pasul " + (currentStep + 1) + " (Operatia: " + targetOp + ") ---");

            DFAgentDescription template = new DFAgentDescription();
            ServiceDescription sd = new ServiceDescription();
            sd.setType("3d-printing-resource");
            template.addServices(sd);

            ArrayList<AID> resources = new ArrayList<>();
            try {
                DFAgentDescription[] result = DFService.search(myAgent, template);
                for (DFAgentDescription dfd : result) {
                    resources.add(dfd.getName());
                }
            } catch (FIPAException fe) {
                fe.printStackTrace();
            }

            if (resources.isEmpty()) {
                log("Eroare: Nu s-a gasit nicio resursa industriala disponibila.");
                btnSend.setEnabled(true);
                currentStep = order_operations.length;
                return;
            }

            ACLMessage cfpMsg = new ACLMessage(ACLMessage.CFP);
            for (AID res : resources) {
                cfpMsg.addReceiver(res);
            }
            cfpMsg.setProtocol(FIPANames.InteractionProtocol.FIPA_CONTRACT_NET);
            cfpMsg.setContent(targetOp);

            isStepRunning = true;

            ContractNetInitiator cnpBehaviour = new ContractNetInitiator(myAgent, cfpMsg) {
                @Override
                protected void handleAllResponses(Vector responses, Vector acceptances) {
                    log("Toate ofertele au fost receptionate. Evaluare... ");
                    
                    AID bestPrinter = null;
                    int lowestCost = Integer.MAX_VALUE;
                    ACLMessage bestPropose = null;

                    for (Object responseObj : responses) {
                        ACLMessage msg = (ACLMessage) responseObj;
                        if (msg.getPerformative() == ACLMessage.PROPOSE) {
                            int cost = Integer.parseInt(msg.getContent());
                            log("Oferta de la " + msg.getSender().getLocalName() + ": Cost Total = " + cost);

                            if (cost < lowestCost) {
                                lowestCost = cost;
                                bestPrinter = msg.getSender();
                                bestPropose = msg;
                            }
                        } else if (msg.getPerformative() == ACLMessage.REFUSE) {
                            log("Agentul " + msg.getSender().getLocalName() + " a refuzat (nu suporta operatia).");
                        }
                    }

                    for (Object responseObj : responses) {
                        ACLMessage msg = (ACLMessage) responseObj;
                        if (msg.getPerformative() == ACLMessage.PROPOSE) {
                            ACLMessage reply = msg.createReply();
                            if (msg.getSender().equals(bestPrinter)) {
                                reply.setPerformative(ACLMessage.ACCEPT_PROPOSAL);
                                log(">> Resursa aleasa: " + bestPrinter.getLocalName() + " cu costul: " + lowestCost);
                            } else {
                                reply.setPerformative(ACLMessage.REJECT_PROPOSAL);
                            }
                            acceptances.add(reply);
                        }
                    }
                    
                    if (bestPrinter == null) {
                        log("Eroare: Nicio resursa nu poate executa operatia " + targetOp);
                        isStepRunning = false;
                        currentStep = order_operations.length;
                    }
                }

                @Override
                protected void handleInform(ACLMessage inform) {
                    log("Confirmare primita de la resursa: " + inform.getSender().getLocalName() + " -> Se trece la executie.");
                    
                    currentStep++; 
                    isStepRunning = false; 
                }
            };

            myAgent.addBehaviour(cnpBehaviour);
        }

        @Override
        public boolean done() {
            return currentStep >= (order_operations != null ? order_operations.length : 0);
        }
    }

    @Override
    protected void takeDown() {
        if (frame != null) frame.dispose();
        System.out.println("[" + getLocalName() + "] Agentul Client a fost oprit.");
    }
}